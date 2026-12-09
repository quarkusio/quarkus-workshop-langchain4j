# Step 05: Testing, evaluation, and observability

This step adds an evaluation harness to the trip planner: deterministic invariant checks, a runtime vehicle-budget judge inside `TripAppropriatenessGuardrail`, and an LLM-as-a-judge evaluator inside Langfuse that scores each planning run against a dataset of samples. OpenTelemetry traces the run, and the score with the judge's reasoning is attached to that trace.

In dev mode, `LangfuseEvaluationSetup` provisions Langfuse at startup: an OpenAI LLM connection for the judge (`judgeModel`, `gpt-5.4-nano`), a numeric `plan-quality` score config, the `trip-plan-samples` dataset seeded from `src/main/resources/evaluation/samples.yaml`, the `plan-quality` evaluator with `evaluation/rubric.txt` as its prompt, and an evaluation rule for the dataset's experiment items. `TracingExecutorSetup` carries the OpenTelemetry context into parallel agent branches so one planning run produces one trace.

The agent pipeline, skills, voting loop, pricing tool, output guardrails, `@McpClientAgent` destination intelligence, synchronous `/trip/plan` endpoint, and browser UI are inherited from Step 04.

## Run

Use Java 21 or newer, Docker or Podman, and a real `OPENAI_API_KEY` for the live evaluation runs.

Start the companion MCP server on port 8085 in a separate terminal:

```bash
cd ../step-04-mcp-server
./mvnw quarkus:dev
```

Then start the trip planner on port 8080:

```bash
./mvnw quarkus:dev
```

Open http://localhost:8080 and http://localhost:8080/q/dev.

## Tests

Offline suite (no API key, no container runtime, no running MCP server):

```bash
./mvnw test
```

Live evaluation suite (needs `../step-04-mcp-server` running and a real model key; the quality run also needs the trip planner running in dev mode so the dataset and evaluator exist in Langfuse):

```bash
./mvnw -Pevals -Dit.test=TripPlannerCompositionLiveIT -Dquarkus.http.test-port=0 verify
./mvnw -Pevals -Dit.test=TripPlanQualityEvaluationLiveIT -Dquarkus.http.test-port=0 \
    -Dquarkus.langfuse.base-url=http://localhost:<port> verify
```

Take the base URL from the Langfuse entry on the Dev UI Dev Services page. Each quality run uses a fresh `step-05-<timestamp>` experiment name and asserts that the invariant checks pass and the `plan-quality` score is at least `0.7` with a non-empty reason.

## Guides

- [LangChain4j Quarkus testing](https://docs.quarkiverse.io/quarkus-langchain4j/dev/testing.html)
- [Langfuse Quarkus integration](https://docs.quarkiverse.io/quarkus-ai-telemetry/dev/langfuse/)
- [Langfuse experiments via OpenTelemetry](https://langfuse.com/integrations/native/opentelemetry/experiments)
- [non-deterministic-no-problem](https://github.com/edeandrea/non-deterministic-no-problem)
