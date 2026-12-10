---
title: "Step 5 - Testing, Evaluation, and Observability"
layout: page
content-toc: true
---
# Step 05 - Testing, Evaluation, and Observability

In Step 04, we connected the planner to weather and points-of-interest tools through MCP so it could use their results when recommending a trip. Even with those details, the model still has to choose activities that fit the customer's request. It might, for example, recommend three days of sightseeing in Rome's historical center when the family specifically asked to visit coastal towns. Miles of Smiles needs to catch that mismatch before relying on customer feedback.

We need a way to check whether changes to our prompts, skills, or models improve the results, or at least don't make them worse. Evaluation gives us a repeatable way to make that comparison.

## Runtime guardrails and offline evaluation

Not every check belongs in the same place. Two mechanisms look similar because both can ask an LLM to judge an output, yet they run at different times and change different things.

A runtime guardrail runs inside a live customer request while the planner is still working. We added deterministic output guardrails in Step 02 to catch malformed JSON, forbidden phrases, and obvious luxury brands. When a check needs more judgment than a static list can provide, a guardrail can call a fast judge model and ask the agent to try again before the customer ever sees the answer.

Offline and asynchronous evaluation runs outside customer requests against saved test cases. Deterministic unit tests verify required structure in CI, scripted model replies verify that the workflow passes real MCP data between agents, and an asynchronous judge scores completed live plans after the run finishes. Because that evaluation happens after the run finishes, its score never alters a customer's plan, and instead lets us compare runs across prompt, skill, or model changes.

```mermaid
flowchart LR
    sample["Same trip request<br/>and expectations"] --> first["First planning run"]
    sample --> second["Run after a change"]
    first --> compare["Compare plans<br/>and scores"]
    second --> compare
```

For those live experiments, we'll use [Langfuse](https://langfuse.com/docs/evaluation/core-concepts), a platform for recording AI application runs and evaluating their results. The [Quarkus Langfuse extension](https://docs.quarkiverse.io/quarkus-ai-telemetry/dev/langfuse/) connects our application to Langfuse, sends planning traces, and lets the application set up the dataset and evaluator. Before starting any containers, we'll build up the verification layers in order:

```mermaid
flowchart LR
    fixtures["Known plans"] --> structure["Do the checks catch defects?"]
    scripts["Scripted replies + MCP data"] --> workflow["Does the workflow pass data correctly?"]
    live["Live model + saved request"] --> quality["Does the plan meet the request?"]
```

## Prepare the working copy

#### Option 1: Continue from Step 04

<mark>Stop dev mode in your Step 04 working copy.</mark> You don't need to replace `pom.xml` up front, because we'll add each dependency only when the section that uses it starts. Use `section-3/step-05` for comparison if you get stuck.

<mark>Remove the Step 04 tests from your working copy: `src/test/java/com/tripplanner/agentic/`, `src/test/java/com/tripplanner/mcp/`, and `src/test/frontend/`.</mark> Those tests remain available in `section-3/step-04`, and Step 05 replaces the active test suite with evaluation checks.

<mark>Follow the page from [Extend the vehicle guardrail with a runtime judge](#extend-the-vehicle-guardrail-with-a-runtime-judge) onwards.</mark>

#### Option 2: Follow the completed Step 05 project

<mark>Copy `section-3/step-05` to a working directory and open that copy. Apply your model-provider settings.</mark> Every file on this page is already there, so you can read through the code and join the hands-on steps at [Run the offline structural tests](#run-the-offline-structural-tests).

The scripted composition test and live quality evaluation need the companion Trip Intelligence MCP server (`section-3/step-04-mcp-server`) running on port 8085. When we reach the Langfuse section at the end of the chapter, you'll also need a container runtime for Dev Services and `OPENAI_API_KEY` set (along with `OPENAI_BASE_URL` if you use an OpenAI-compatible endpoint).

## Extend the vehicle guardrail with a runtime judge

We'll start with the runtime side, extending the Step 02 output guardrail with no POM changes at all. An economy-budget customer should not receive an expensive vehicle recommendation. The existing brand list in `TripAppropriatenessGuardrail` catches an obvious luxury brand such as Ferrari, yet it can miss an expensive model from another manufacturer. Adding a judge model inside the guardrail lets it inspect the recommendation during live planning and ask the vehicle agent to try again before the workflow continues.

The budget judge returns a verdict and a reason, which we'll represent with a Java record.

<mark>Create `src/main/java/com/tripplanner/guardrails/BudgetVerdict.java`:</mark>

**BudgetVerdict.java**
```java
{snippet:insert("section-3/step-05/src/main/java/com/tripplanner/guardrails/BudgetVerdict.java")}
```

<mark>Create `src/main/java/com/tripplanner/guardrails/VehicleBudgetJudge.java`:</mark>

**VehicleBudgetJudge.java**
```java
{snippet:insert("section-3/step-05/src/main/java/com/tripplanner/guardrails/VehicleBudgetJudge.java")}
```

The judge reads the budget tier together with the vehicle type, model, and the recommending agent's reasoning. Its prompt asks it to reject a recommendation when it is uncertain whether the vehicle fits an economy budget.

Unlike the workflow agents that read and write values in `AgenticScope`, the budget judge is a standalone model helper called directly from the guardrail. `@RegisterAiService` creates a CDI bean for an interface whose methods send `@SystemMessage` and `@UserMessage` prompts to a configured model (`judgeModel` here) and deserialize the reply into `BudgetVerdict`. It also carries `@ApplicationScoped` because `VehicleAdvisorAgent` runs inside `@ParallelAgent` on worker threads where no HTTP request context is active, so the default `@RequestScoped` scope would fail with `RequestScoped context was not active`.

<mark>Update the highlighted lines in `src/main/java/com/tripplanner/guardrails/TripAppropriatenessGuardrail.java` to inject and call the judge:</mark>

**TripAppropriatenessGuardrail.java**
```java hl_lines="24-26 36-37 81-95"
{snippet:insert("section-3/step-05/src/main/java/com/tripplanner/guardrails/TripAppropriatenessGuardrail.java")}
```

For economy budgets, the guardrail still rejects brands in `OBVIOUS_LUXURY_BRANDS` without calling the judge. Other recommendations go to the judge, whose verdict determines whether the guardrail asks the vehicle agent for an affordable alternative.

<mark>Add the `judgeModel` block to `src/main/resources/application.properties`:</mark>

**application.properties (judgeModel)**
```properties
{snippet:insert("section-3/step-05/src/main/resources/application.properties:16", "22")}
```

<mark>Also add the test fallback key to `src/test/resources/application.properties` so offline and scripted tests start without a live API key:</mark>

**src/test/resources/application.properties (judgeModel key)**
```properties
quarkus.langchain4j.openai.judgeModel.api-key=$\{OPENAI_API_KEY:test}
```

The budget judge uses its own model configuration, so you can tune or swap it independently of the agents that generate the plan. It runs on a smaller model than the planner because its job is a narrow verdict on one recommendation during a live request.

## Check plan structure offline

Now we shift from runtime guardrails to offline evaluation tests. Before asking any judge to score a live plan, we need to verify that a plan is structurally complete and that our checks catch defects reliably. A missing itinerary day or invalid cost is a definite error, so a unit test can catch it in milliseconds without calling an LLM or starting containers.

### Add the evaluation testing dependency

<mark>In `pom.xml`, add `quarkus-langchain4j-testing-evaluation-junit5` to `<dependencies>` (you can remove `rest-assured` if it is still there from Step 04):</mark>

**pom.xml (evaluation dependency)**
```xml
{snippet:insert("section-3/step-05/pom.xml:83", "87")}
```

<mark>Update the `<includes>` block inside `maven-surefire-plugin` in `pom.xml` so `./mvnw test` runs the offline evaluation tests:</mark>

**pom.xml (surefire includes)**
```xml
{snippet:insert("section-3/step-05/pom.xml:138", "141")}
```

<mark>Add the `evals` profile inside `<profiles>` in `pom.xml` so Maven Failsafe can run the `*LiveIT` integration tests on demand without affecting `./mvnw test`:</mark>

**pom.xml (evals profile)**
```xml
{snippet:insert("section-3/step-05/pom.xml:185", "216")}
```

### Define sample requests

The Rome example gives us a repeatable question: does a plan for a three-day family trip include a coastal town? A sample saves the planner inputs alongside a description of an acceptable result so every test layer can reuse the same requests.

<mark>Create `src/main/resources/evaluation/samples.yaml`:</mark>

**samples.yaml**
```yaml
{snippet:insert("section-3/step-05/src/main/resources/evaluation/samples.yaml")}
```

In `rome-family-three-days`, `parameters` holds the trip request and `expected-output` describes what a satisfactory plan contains, including family-friendly activities and a coastal town. Several itineraries could meet those requirements, so the sample does not prescribe exact wording or stops. The structural tests read the request parameters to verify details such as the number of days, and the Langfuse judge we'll add later compares the generated plan with `expected-output`.

The samples live under `src/main/resources` because both the offline test harness and the Langfuse startup loader read them from there.

### Add the structural checks and fixture tests

<mark>For the hands-on route, copy the offline evaluation files from `section-3/step-05` to the same paths in your working copy:</mark>

- `src/test/java/com/tripplanner/evaluation/TripPlanText.java`
- `src/test/java/com/tripplanner/evaluation/KnownBadOutputs.java`
- `src/test/java/com/tripplanner/evaluation/TripPlanInvariantStrategy.java`
- `src/test/java/com/tripplanner/evaluation/TripPlanInvariantStrategyTest.java`
- `src/test/java/com/tripplanner/evaluation/TripPlanEvaluationHarnessTest.java`
- `src/test/resources/evaluation/known-bad.yaml`

`TripPlanText` converts plans to JSON for evaluation and parses that JSON when structural checks inspect a field. `TripPlanInvariantStrategy` implements `EvaluationStrategy<String>` so the evaluation module can run it against each sample.

**TripPlanInvariantStrategy.java (the checks)**
```java
{snippet:insert("section-3/step-05/src/test/java/com/tripplanner/evaluation/TripPlanInvariantStrategy.java:26", "71")}
```

The requested duration comes from the sample's third parameter. The strategy collects every problem it finds instead of stopping at the first one:

- The vehicle must have a type, model, and reasoning, and the plan needs a route overview.
- The itinerary must have exactly the requested number of days, each with a title, description, and overnight stop.
- Day numbers must be unique, fall between 1 and the requested duration, and leave no gaps.
- The total cost must be a plain, non-negative euro amount.

A plan with no problems scores 1, and anything else scores 0 with the list of problems as the reason. To check that the strategy detects defects, `known-bad.yaml` contains plans with a missing vehicle, a gap in the itinerary, a negative or non-numeric cost, and an empty output. `TripPlanInvariantStrategyTest` verifies that each fails for the expected reason and that a complete plan passes. `TripPlanEvaluationHarnessTest` checks that the harness loads `samples.yaml`, applies each sample's requested duration, rejects a fixed one-day plan across longer trips, and saves a JSON report.

### Run the offline structural tests

<mark>Run the default test suite from your working copy:</mark>

#### Linux / macOS

```bash
./mvnw test
```

#### Windows

```cmd
.\mvnw.cmd test
```

These tests finish in a few seconds without starting containers or calling a model. If a deliberately broken plan passes, or a valid fixture fails, fix the checks before relying on them. They confirm the checks work, yet they do not verify that the agents exchange the right information during a real planning run.

## Test workflow wiring with scripted responses

Next we test whether the agents pass the right data through the workflow. `TripPlannerCompositionLiveIT` replaces the chat model with scripted replies while the two `@McpClientAgent` subagents call the running Trip Intelligence server. With model responses fixed, a failed assertion points to the workflow or its MCP data rather than model wording.

<mark>For the hands-on route, copy `src/test/java/com/tripplanner/evaluation/TripPlannerCompositionLiveIT.java` from `section-3/step-05` to the same path in your working copy.</mark>

`TripPlannerCompositionLiveIT` runs two checks:

- The first plans a Rome trip, confirms that the weather forecast and seeded points of interest from the MCP server reached the itinerary planner's prompt, and runs `TripPlanInvariantStrategy` on the output.
- The second plans two trips in a row and checks that each plan keeps its own request's destination.

Before each test, it probes the MCP server on port 8085 and skips if the server is not running the sunny fixture.

<mark>With `section-3/step-04-mcp-server` running on port 8085, run the composition IT from your working copy:</mark>

#### Linux / macOS

```bash
./mvnw -Pevals -Dit.test=TripPlannerCompositionLiveIT -Dquarkus.http.test-port=0 verify
```

#### Windows

```cmd
.\mvnw.cmd -Pevals -Dit.test=TripPlannerCompositionLiveIT -Dquarkus.http.test-port=0 verify
```

## Trace and score live plans with Langfuse

The composition test confirms that the workflow wires its agents and MCP data together, yet scripted replies cannot tell us whether the configured model recommends suitable activities. Now we add OpenTelemetry and Langfuse so we can run the real model against saved samples, capture every agent and MCP call in one trace, and have an asynchronous judge score the finished plan.

### Add OpenTelemetry and Langfuse

<mark>In `pom.xml`, add `<quarkus-langfuse.version>0.9.3</quarkus-langfuse.version>` inside `<properties>`, then add the tracing, Langfuse, YAML, and polling dependencies to `<dependencies>` alongside the evaluation dependency:</mark>

**pom.xml (tracing and Langfuse dependencies)**
```xml
{snippet:insert("section-3/step-05/pom.xml:88", "105")}
```

Each dependency has a specific role:

- `quarkus-opentelemetry` instruments Quarkus and LangChain4j calls into OpenTelemetry spans.
- `quarkus-langfuse` exports those spans to Langfuse, starts Langfuse Dev Services in dev mode, and provides the `LangfuseOperations` API client.
- `jackson-dataformat-yaml` lets `LangfuseEvaluationSetup` read `samples.yaml` at startup.
- `awaitility` lets the quality integration test poll Langfuse while the asynchronous evaluator scores the finished trace.

<mark>Add the Langfuse and OpenTelemetry dev settings to `src/main/resources/application.properties`:</mark>

**application.properties (Langfuse and tracing)**
```properties
{snippet:insert("section-3/step-05/src/main/resources/application.properties:33", "38")}
```

`quarkus-langfuse` exports spans through its own span processor, so we disable both the generic OTLP exporter and the unused Grafana LGTM Dev Service in dev mode. Turning LGTM off avoids starting an extra observability container alongside the Langfuse stack.

### Write the evaluation rubric

Unit tests can check whether the itinerary has three days, whereas assessing whether its activities suit a family requires judgment. We'll give the Langfuse evaluator a rubric that tells it how to compare the finished plan with the sample's requirements.

<mark>Create `src/main/resources/evaluation/rubric.txt`:</mark>

**rubric.txt**
```text
{snippet:insert("section-3/step-05/src/main/resources/evaluation/rubric.txt")}
```

For the Rome sample, Langfuse replaces `\{\{input}}` with the saved trip request, `\{\{output}}` with the generated plan JSON, and `\{\{ground_truth}}` with the requirements in `expected-output`. The rubric asks the judge to check each requirement without penalizing different wording, order, or extra detail. The result is a score with an explanation of any missed requirements.

### Configure the Langfuse evaluator and trace context

Starting dev mode copies `samples.yaml` into a Langfuse dataset and registers `rubric.txt` as an evaluator. When the quality test runs a sample, Langfuse receives the completed plan through its trace, applies the rubric asynchronously in its worker container, and records a score. `LangfuseEvaluationSetup` provisions the dataset, model connection, and evaluator through `LangfuseOperations`.

<mark>Create `src/main/java/com/tripplanner/evaluation/LangfuseEvaluationSetup.java`:</mark>

**LangfuseEvaluationSetup.java**
```java
{snippet:insert("section-3/step-05/src/main/java/com/tripplanner/evaluation/LangfuseEvaluationSetup.java")}
```

At startup, `onStart()` checks whether `trip.evaluation.langfuse-setup.enabled` is true. When it is, the setup creates the model connection and the `trip-plan-samples` dataset, then registers the rubric as an evaluator named `plan-quality`. Its evaluation rule selects experiment items from that dataset and supplies the request, generated plan, and expected output to the rubric. When `judgeModel` uses an OpenAI-compatible base URL instead of the default OpenAI endpoint, `createLlmConnection()` forwards that URL to Langfuse automatically.

The evaluator returns a score between 0 and 1, where 1 means the plan meets every requirement, with a sentence explaining any missed requirements. The test retrieves this score by its `plan-quality` name, so the evaluator and test must use the same name.

The setup reuses existing objects and updates dataset items by sample name, so restarting dev mode against the same Langfuse instance does not add duplicate samples. If a setup call fails, the application logs a warning and continues starting. The quality test needs both the dataset and evaluator, so we'll verify those startup messages before running it.

> [!NOTE]
> **Using a local OpenAI-compatible endpoint**
> The judge runs inside the Langfuse worker container, so `localhost` refers to that container rather than your workstation. If `OPENAI_BASE_URL` points to a local service such as Ollama, set the container-reachable host address such as `http://host.docker.internal:11434/v1` in `createLlmConnection()` or in the Langfuse UI's LLM Connections settings. If you use a provider without an OpenAI-compatible endpoint, you can skip the live quality run while keeping the offline and scripted composition suites.

Because vehicle and itinerary research run in parallel, their worker threads do not carry the current OpenTelemetry context by default. Without context propagation, one planning run splits into several unrelated traces. `TracingExecutorSetup` wraps the Quarkus managed executor that LangChain4j uses for parallel branches so every agent call appears under the same planning trace.

**TracingExecutorSetup.java**
```java
{snippet:insert("section-3/step-05/src/main/java/com/tripplanner/agentic/TracingExecutorSetup.java:20", "31")}
```

<mark>For the hands-on route, copy the tracing setup and Langfuse evaluation files from `section-3/step-05` to the same paths in your working copy:</mark>

- `src/main/java/com/tripplanner/agentic/TracingExecutorSetup.java`
- `src/test/java/com/tripplanner/evaluation/LangfuseDatasetSampleLoader.java`
- `src/test/java/com/tripplanner/evaluation/TripPlanExperimentRunner.java`
- `src/test/java/com/tripplanner/evaluation/TripPlanQualityEvaluationLiveIT.java`
- `src/test/resources/application.properties` (adds the `%test`, `%mcp`, and `%evals` profiles so offline and scripted tests keep Langfuse Dev Services disabled while the live quality IT connects to dev mode's Langfuse instance)

### Run the quality evaluation

`TripPlanQualityEvaluationLiveIT` generates a live plan for the Rome sample, checks its structure with `TripPlanInvariantStrategy`, and waits for Langfuse to score its recommendations against the saved requirements.

Before planning, the test verifies that the MCP server is running the sunny fixture and that the `trip-plan-samples` dataset exists in Langfuse. It loads the `rome-family-three-days` item and passes it to `TripPlanExperimentRunner`:

**TripPlanQualityEvaluationLiveIT.java (running the dataset item)**
```java
{snippet:insert("section-3/step-05/src/test/java/com/tripplanner/evaluation/TripPlanQualityEvaluationLiveIT.java:49", "56")}
```

The runner records the planning calls in one root span and returns the plan together with its trace id. The test verifies the structural checks locally before polling Langfuse for the asynchronous judge's score:

**TripPlanQualityEvaluationLiveIT.java (waiting for the score)**
```java
{snippet:insert("section-3/step-05/src/test/java/com/tripplanner/evaluation/TripPlanQualityEvaluationLiveIT.java:63", "72")}
```

Langfuse evaluates the plan in its worker container, so the test polls for the trace's `plan-quality` score for up to 90 seconds. It passes when the structural checks succeed, the score is at least 0.7, and the judge supplies a non-empty explanation.

The test's `evals` profile connects to the Langfuse instance started by dev mode, using the Dev Services credentials and keeping the generic OTLP exporter off because the Langfuse extension exports traces directly:

**src/test/resources/application.properties (quality evaluation profile)**
```properties
{snippet:insert("section-3/step-05/src/test/resources/application.properties:30", "33")}
```

Keep dev mode running while you evaluate plans and inspect their traces. The first dev mode start after adding `quarkus-langfuse` takes longer than usual because Dev Services pulls and starts the Langfuse containers. The quality test is skipped unless you pass dev mode's Langfuse URL through `quarkus.langfuse.base-url`.

<mark>Start dev mode in your working project with `./mvnw quarkus:dev` (`.\mvnw.cmd quarkus:dev` on Windows), with `OPENAI_API_KEY` set, and keep `section-3/step-04-mcp-server` running. Open the Dev UI at [http://localhost:8080/q/dev-ui](http://localhost:8080/q/dev-ui), go to **Dev Services**, and copy the `quarkus.langfuse.base-url` value from the Langfuse entry.</mark>

![The Dev UI Dev Services page showing the Langfuse container with its injected configuration: API endpoint, host, port, UI URL, login credentials, and API keys](../../images/section-3-step-07-devui-dev-services.png)

The same page lists the Langfuse login, `quarkus@quarkus.io` with the password `quarkuslangfuse`. The Extensions page also has a Quarkus Langfuse card with a direct link to the Langfuse UI.

<mark>Check the dev mode log for the five `Langfuse evaluation setup` ready messages (LLM connection, score config, dataset, evaluator, and evaluation rule) before running the test.</mark> If the log reports a warning, resolve that failure before continuing.

<mark>In a second terminal, run the quality IT from your working copy, using the URL you copied:</mark>

#### Linux / macOS

```bash
./mvnw -Pevals -Dit.test=TripPlanQualityEvaluationLiveIT -Dquarkus.http.test-port=0 \
    -Dquarkus.langfuse.base-url=http://localhost:<port> verify
```

#### Windows

```cmd
.\mvnw.cmd -Pevals -Dit.test=TripPlanQualityEvaluationLiveIT -Dquarkus.http.test-port=0 -Dquarkus.langfuse.base-url=http://localhost:<port> verify
```

<details class="info">
<summary>Complete quality IT</summary>

**TripPlanQualityEvaluationLiveIT.java**
```java
{snippet:insert("section-3/step-05/src/test/java/com/tripplanner/evaluation/TripPlanQualityEvaluationLiveIT.java")}
```

</details>


## Inspect the score and the planning trace

A passing test tells us that the plan met the structural checks and scored at least 0.7. To understand which requirements affected the score, we need to read the judge's explanation alongside the plan and trace.

<mark>Open Langfuse from the Quarkus Langfuse card, log in, and go to **Tracing**. Open the `trip-plan-evaluation` trace, select its root span in the tree, and select the **Scores** tab.</mark>

![The trip-plan-evaluation trace in Langfuse with the full agent tree, from the MCP weather and points-of-interest calls through the vehicle, itinerary, evaluator, and cost agents, and a plan-quality score of 0.85 on the root span with the judge's reasoning](../../images/section-3-step-07-langfuse-score.png)

Read the `plan-quality` score and its explanation first. Compare any missed requirement with the saved sample and the generated plan before deciding whether the planner needs a change. A low score can also reflect a mistaken judgment, so the explanation matters as much as the number.

The trace shows the calls that produced the plan. The MCP weather and points-of-interest calls feed the vehicle advisor and itinerary planner, the evaluators and any vehicle revision follow, and then the cost estimator calls its pricing tool. The header shows latency, cost, and token counts for the run. The score sits on the root span, where the experiment records the completed plan.

<mark>Open the score's comment and find any requirement the judge says was missed.</mark> Check the plan against that requirement. If the plan is wrong, inspect the relevant agent's prompt and response. For a recommendation that depends on weather or points of interest, check the MCP tool result as well. If the explanation misreads the plan, review the rubric before treating the score as evidence of a regression.

<details class="info">
<summary>How the trace becomes a dataset experiment</summary>

The experiment name is `step-05-` followed by the current time, so each run of the IT shows up as a separate run of the dataset in Langfuse. The helper bean runs the planner inside a root span:

**TripPlanExperimentRunner.java**
```java
{snippet:insert("section-3/step-05/src/test/java/com/tripplanner/evaluation/TripPlanExperimentRunner.java:34", "55")}
```

`@WithSpan("trip-plan-evaluation")` opens a span for the whole planning run, so every agent, guardrail, and MCP call is recorded beneath it. The attributes on that span turn the trace into an experiment item:

- `langfuse.experiment.dataset.id` and `langfuse.experiment.item.id` tie the trace to the dataset item it came from.
- `langfuse.experiment.id` and `langfuse.experiment.name` both get the experiment name, which groups the trace with the other items of the same run.
- `langfuse.experiment.item.root_observation_id` is the span's own id, which tells Langfuse where the result of the run is.
- `langfuse.experiment.item.expected_output` carries the sample's expected output, which the judge reads as `\{\{ground_truth}}`.
- `langfuse.observation.input` and `langfuse.observation.output` hold the trip request and the rendered plan, which become `\{\{input}}` and `\{\{output}}`.
- `langfuse.trace.tags` tags the trace with `evaluation`, and the two `langfuse.trace.metadata.*` attributes record the sample id and the planner's model name, so you can filter traces by them when you run the IT several times.

</details>


## Compare plans after a change

To compare results, we need a second evaluation of the same request. <mark>Change a planner prompt or skill, then rerun the quality test with dev mode still running.</mark> Keep the sample requirements and rubric unchanged so both plans are assessed against the same criteria.

<mark>Go to **Datasets**, open `trip-plan-samples`, and select the **Experiments** tab. Select two runs and click **Compare**.</mark>

![Two step-05 experiment runs of the trip-plan-samples dataset compared in Langfuse, showing the trip request input and plan_quality scores of 0.80 and 0.75 with a -0.05 delta](../../images/section-3-step-05-langfuse-dataset-runs.png)

Each quality test adds an experiment for the `rome-family-three-days` item. The comparison shows both generated plans and their scores beside the request and expected output. <mark>Open the speech-bubble icon next to each score to read the judge's reasoning.</mark> Compare the explanations with the plans to see whether the change addressed the requirement you were interested in. A single pair of runs is only a starting point because both generation and judging can vary between runs.

### Adjust the rubric

If the judge repeatedly misinterprets a requirement, try making the rubric more specific. <mark>Open **Evaluators** and select **plan-quality**.</mark>

The evaluator's prompt contains the rubric from `rubric.txt`. You can edit it here and rerun the quality test to inspect the judge's explanation with the revised instructions. Changing the rubric also changes the basis for the score, so treat this as an adjustment to the evaluation itself.

<mark>Copy any rubric changes you want to keep into `src/main/resources/evaluation/rubric.txt`.</mark> Dev Services removes the Langfuse containers when dev mode stops, and the next start recreates the evaluator from that file.

### Inspect model costs and latency

<mark>Open the project dashboard to inspect model costs and timing across the recorded runs.</mark> The trace names identify the agents and tools, which helps locate the calls responsible for a slow or expensive plan.

![The Langfuse project dashboard showing trip-plan-evaluation traces, gpt-5.4-mini and gpt-5.4 model token usage and costs, and plan-quality evaluation scores](../../images/section-3-step-05-langfuse-dashboard.png)

<mark>Scroll down to the latency charts and hover over a trace name.</mark> The tooltip shows the agent class and method so you can locate the corresponding code.

![The Langfuse dashboard latencies view with per-trace, per-generation, and per-observation timing percentiles](../../images/section-3-step-07-langfuse-latencies.png)

## Further reading

Eric Deandrea's [non-deterministic-no-problem](https://github.com/edeandrea/non-deterministic-no-problem) project uses the same Quarkus Langfuse extension and goes further than this step. It detects drift in a running application with a guardrail and scores whole sessions as well as single traces. The Langfuse documentation on [running experiments through OpenTelemetry](https://langfuse.com/integrations/native/opentelemetry/experiments) describes the `langfuse.experiment.*` attributes the quality run sets.

## What's next?

We can now test and evaluate the planning pipeline whenever a prompt, skill, or model changes, yet every trip still finishes inside one synchronous HTTP request with no pause for customer approval. In Step 06, we'll wrap this verified pipeline in an event-driven Quarkus Flow workflow backed by Kafka so the customer can take their time reviewing a plan before approving or rejecting the booking.

[Continue to Step 06 - Event-Driven Agentic Workflows with Quarkus Flow](../step-06/)
