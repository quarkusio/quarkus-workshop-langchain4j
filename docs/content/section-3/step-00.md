---
title: "Step 0 - Trip Planner Agents Crash Course"
layout: page
content-toc: true
---
# Step 00 - Welcome to the Trip Planner

Whether you just finished building the fleet operations system in Section 2 or jumped straight into Section 3, welcome to the enterprise patterns track. Over the next seven steps, we'll take a working multi-agent application and add the capabilities needed to run it reliably in production, including dynamic skills, output and tool guardrails, evaluator voting loops, remote MCP data, automated evaluation with Langfuse, and crash-resilient workflows with Quarkus Flow.

Before adding those capabilities, let's set up your working project and take a short tour of how agents and workflows are built in Quarkus LangChain4j using the starter code in `section-3/step-00`. If you already completed Section 2, set up your working copy below and skim the walkthrough as a quick refresher.

## A new scenario

Miles of Smiles, the fictional car rental company behind this workshop, wants a Customer Trip Planner application. Customers enter their destination, travel dates, group size, trip style, budget, and personal preferences, and the planner returns a recommended rental vehicle, a day-by-day route and itinerary, and an itemized cost estimate.

```mermaid
flowchart LR
    Family[Family vacation\nItalian Riviera] --> Planner[Trip planner]
    Adventure[Adventure trip\nSwiss Alps] --> Planner
    Business[Business travel\nmeetings + leisure] --> Planner
    Planner --> Vehicle[Vehicle]
    Planner --> Route[Route & itinerary]
    Planner --> Costs[Cost estimate]
```

The starter project in `section-3/step-00` already includes the browser UI for the trip form and results page, along with a baseline set of agents that generate a complete plan.

![Trip planner form with destination, dates, travelers, trip type, budget, and preferences](../../images/section-3-trip-form.png)

## Preparing a working copy

Make sure you have completed the [workshop requirements](../../requirements/) first, including Java 21 or newer, the [workshop repository](../../requirements/#getting-the-workshop-material), and an `OPENAI_API_KEY` (or a compatible model endpoint).

You can work through Section 3 in two ways. If you want to build each feature hands-on, create a working copy of `section-3/step-00` now and keep evolving that directory from step to step. If you prefer to read along and run the finished solutions, you can open `section-3/step-00` directly here and switch to each step's directory (`step-01`, `step-02`, and so on) as you progress. Each completed step directory also works as a reference if your working copy gets stuck.

<mark>Copy `section-3/step-00` to a working directory outside the step folders and open that copy in your IDE.</mark> All file paths and commands below refer to this project directory.

## Configuring the model and agentic extension

Two Quarkus LangChain4j extensions power the baseline project in `pom.xml`:

**pom.xml (LangChain4j extensions)**
```xml
{snippet:insert("section-3/step-00/pom.xml:45", "52")}
```

`quarkus-langchain4j-openai` connects the application to OpenAI (or any OpenAI-compatible server), while `quarkus-langchain4j-agentic` generates CDI beans from your agent and workflow interfaces at build time.

The model connection is configured in `src/main/resources/application.properties`:

**application.properties**
```properties
{snippet:insert("section-3/step-00/src/main/resources/application.properties")}
```

The configuration reads your API key from the `OPENAI_API_KEY` environment variable and defaults to `gpt-5.4-mini`, with overrides available through `OPENAI_BASE_URL` and `OPENAI_MODEL`. Enabling `log-requests` and `log-responses` prints the JSON payloads sent to and returned by the model in your terminal, which will come in handy when inspecting prompts and tool calls in later steps.

## Defining agents and structured outputs

In Quarkus LangChain4j, an agent is a plain Java interface with a method annotated with `@Agent` and `@UserMessage`. Let's look at `VehicleAdvisorAgent` in `src/main/java/com/tripplanner/agentic/agents/VehicleAdvisorAgent.java`:

**VehicleAdvisorAgent.java**
```java
{snippet:insert("section-3/step-00/src/main/java/com/tripplanner/agentic/agents/VehicleAdvisorAgent.java")}
```

Three details on this interface shape how the agent runs:

- `@UserMessage` defines the prompt template sent to the language model. Placeholders such as `\{destination}` and `\{travelers}` are filled automatically from the method parameters of the same name. You can also pair `@UserMessage` with `@SystemMessage` when you want separate system-level instructions.
- The method returns `TripPlan.VehicleRecommendation`, a Java record defined in `TripPlan.java`. Instead of returning raw text that your code has to parse, Quarkus LangChain4j instructs the model to respond with matching JSON and deserializes the answer into that record automatically.
- `@Agent` registers the method as an agent and sets `outputKey = "vehicle"`. Every multi-agent run shares a state map called `AgenticScope`, and `outputKey` is the key under which this agent's return value is stored in that scope so downstream agents can read it.

<mark>Open `src/main/java/com/tripplanner/agentic/agents/ItineraryPlannerAgent.java` as well</mark> and compare its structure. It follows the exact same pattern, taking the destination, start date, duration, trip type, and preferences and storing an `ItineraryResult` record (with a route overview and list of daily stops) under `outputKey = "itineraryResult"`.

## Orchestrating agents in parallel and in sequence

Rather than calling each agent manually and managing threads or intermediate variables yourself, you compose agents into workflows using declarative annotations.

Vehicle selection and itinerary planning both depend on the customer's trip request, and neither needs the other's answer. `ResearchPhase` runs them at the same time using `@ParallelAgent`:

**ResearchPhase.java**
```java
{snippet:insert("section-3/step-00/src/main/java/com/tripplanner/agentic/workflow/ResearchPhase.java")}
```

When `research()` is called, `VehicleAdvisorAgent` and `ItineraryPlannerAgent` execute concurrently on separate threads and write `vehicle` and `itineraryResult` into the shared `AgenticScope`. Once both finish, the static `@Output` method runs in plain Java to summarize the phase without making an extra model call.

Next, `CostEstimatorAgent` estimates the trip budget using the outputs from both research agents:

**CostEstimatorAgent.java**
```java
{snippet:insert("section-3/step-00/src/main/java/com/tripplanner/agentic/agents/CostEstimatorAgent.java")}
```

The first two parameters of `estimateCosts()`, `vehicle` and `itineraryResult`, match the `outputKey` names written by `VehicleAdvisorAgent` and `ItineraryPlannerAgent`. The framework pulls both records out of `AgenticScope`, combines them with `travelers` and `budget` from the original request, and stores the resulting `CostEstimate` under `outputKey = "costs"`.

At the top level, `TripPlannerSystem` chains the research phase and the cost estimator together with `@SequenceAgent`:

**TripPlannerSystem.java**
```java
{snippet:insert("section-3/step-00/src/main/java/com/tripplanner/agentic/workflow/TripPlannerSystem.java")}
```

```mermaid
flowchart TD
    Request["TripRequest parameters\n(written into AgenticScope)"] --> Research

    subgraph Sequence ["TripPlannerSystem (@SequenceAgent)"]
        subgraph Research ["ResearchPhase (@ParallelAgent)"]
            Vehicle["VehicleAdvisorAgent\noutputKey = vehicle"]
            Itinerary["ItineraryPlannerAgent\noutputKey = itineraryResult"]
        end
        Research -->|"vehicle + itineraryResult\nvia AgenticScope"| Costs["CostEstimatorAgent\noutputKey = costs"]
        Costs --> Output["@Output method\nassembles TripPlan"]
    end

    Output --> Client[JSON response to browser]
```

`@SequenceAgent` runs `ResearchPhase` first and `CostEstimatorAgent` second, then passes `vehicle`, `itineraryResult`, and `costs` from `AgenticScope` into its static `@Output` method to build the final `TripPlan` record. Extending `MonitoredAgent` tells Quarkus LangChain4j to record execution traces, token counts, and timings for the Quarkus Dev UI.

Finally, `TripPlannerResource` in `src/main/java/com/tripplanner/resource/TripPlannerResource.java` is a standard Quarkus REST controller that injects `TripPlannerSystem` with `@Inject` and exposes `POST /trip/plan` for the browser UI.

## Running the baseline planner

Let's run the starter project and inspect one trip run in the Quarkus Dev UI.

<mark>From your working directory, start Quarkus in dev mode in a terminal where `OPENAI_API_KEY` is set:</mark>

#### Linux / macOS

```bash
./mvnw quarkus:dev
```

#### Windows

```cmd
.\mvnw.cmd quarkus:dev
```

<mark>Open [http://localhost:8080](http://localhost:8080) in your browser, fill in any destination and trip details (or keep the defaults and type `Swiss Alps` as the destination), and click **Generate Trip Plan**.</mark> After a few seconds, the page displays a vehicle recommendation, a route overview, a daily itinerary, and a cost breakdown.

Now let's see what happened behind the scenes. <mark>Open the Quarkus Dev UI at [http://localhost:8080/q/dev-ui](http://localhost:8080/q/dev-ui) (or press `d` in the dev mode terminal) and find the **LangChain4j Agentic** card on the Extensions page.</mark>

![Dev UI Extensions page with the LangChain4j Agentic card showing Agents, Topology, Executions, and Testing](../../images/section-3-step-01-devui-extensions.png)

<mark>Click **Topology** on the LangChain4j Agentic card.</mark> The graph renders `planTrip` as a sequence containing the parallel `research` node (`recommendVehicle` and `planItinerary`) followed by `estimateCosts`, along with the `AgenticScope` keys flowing between them.

![Dev UI Topology view for Step 00 showing planTrip containing the parallel research phase with recommendVehicle and planItinerary followed by estimateCosts](../../images/section-3-step-00-devui-topology.png)

<mark>Go back and click **Executions**, then expand your `planTrip` run.</mark> Because `TripPlannerSystem` extends `MonitoredAgent`, you can see `recommendVehicle` and `planItinerary` overlapping on the timeline during the parallel research phase, followed by `estimateCosts` once both finish, together with each agent's inputs, outputs, duration, and token count.

![Dev UI Executions view for Step 00 showing recommendVehicle and planItinerary running in parallel under research before estimateCosts](../../images/section-3-step-00-devui-executions.png)

## What's next?

Right now, `VehicleAdvisorAgent` and `ItineraryPlannerAgent` rely on a few lines of general road-trip advice hardcoded inside their `@UserMessage` prompts, with no specialized guidance for family holidays, mountain adventures, or business trips. In Step 01, we'll move travel expertise into Markdown skill files that agents can discover and load on demand at runtime.

[Continue to Step 01 - Agent Skills and Discovery](../step-01/)

## Troubleshooting

<details class="warning">
<summary>Error: OPENAI_API_KEY not set</summary>

<mark>Set the environment variable in the terminal used to run the application.</mark> For Linux or macOS:

```bash
export OPENAI_API_KEY=sk-your-key-here
```

<mark>Then restart `./mvnw quarkus:dev` from your working directory.</mark>

</details>
