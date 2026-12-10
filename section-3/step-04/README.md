# Step 04: MCP integration with non-AI agents

This step connects the trip planner to the companion Trip Intelligence MCP server (`../step-04-mcp-server`) and invokes its weather and points-of-interest tools as declarative `@McpClientAgent` interfaces (`WeatherAgent`, `PointsOfInterestAgent`) before any language model runs.

The agent pipeline, skills, voting loop, pricing tool, output guardrails, synchronous `/trip/plan` endpoint, and browser UI are inherited from Step 03. Vehicle and itinerary research agents now receive weather and POI data from the shared scope, `TripPlannerResource` validates trip durations of 1 to 30 days, and `GuardrailExceptionMapper` maps `TripIntelligenceException` to HTTP 502 (`intelligence_unavailable`).

## Run

Use Java 21 or newer, Docker or Podman (for the MCP server's PostgreSQL Dev Service), and a real `OPENAI_API_KEY`.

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

```bash
./mvnw test
```

The default Surefire suite runs `McpAgentTest` and `DestinationEvidenceTest` without needing an API key, container runtime, or running MCP server. To run the opt-in MCP workflow integration test against a running `step-04-mcp-server`, use `./mvnw verify -DskipITs=false -Dit.test=TripPlannerMcpWorkflowIT`.

## Guides

- [Quarkus MCP Server](https://docs.quarkiverse.io/quarkus-mcp-server/dev/index.html)
- [Quarkus LangChain4j MCP Client](https://docs.quarkiverse.io/quarkus-langchain4j/dev/mcp.html)
- [LangChain4j Non-AI Agents](https://docs.langchain4j.dev/tutorials/agents/#non-ai-agents)
- [LangChain4j MCP-based Tool Agents](https://docs.langchain4j.dev/tutorials/agents/#mcp-based-tool-agents)
