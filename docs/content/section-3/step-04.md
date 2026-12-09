---
title: "Step 4 - MCP Integration with Non-AI Agents"
layout: page
content-toc: true
---
# Step 04 - MCP Integration with Non-AI Agents

The Miles of Smiles trip planner now checks its recommendations with guardrails and refines the vehicle through an evaluator panel, but every itinerary is still based on what the language model already knows. It has no way to check whether the destination will be rainy next week or which attractions are actually open to visitors. Customers are starting to notice that a sunny outdoor itinerary sometimes lands in the middle of a week of thunderstorms. (Management's suggestion to rename these "immersive weather experiences" was not well received.)

We'll fix this with a Trip Intelligence MCP server, a companion Quarkus service that exposes weather forecasts and points of interest as MCP tools. On the trip planner side, two new `@McpClientAgent` interfaces call these tools before any language model runs and write the results into the workflow's shared state. The itinerary planner and vehicle advisor then work from real destination data.

## Fetching destination data before planning

Each trip starts by fetching weather and points of interest from the Trip Intelligence MCP server. The workflow makes both calls in parallel, checks the returned data, and then passes it to the itinerary and vehicle agents.

```mermaid
flowchart TD
    request[Trip request] --> intelligence[Fetch destination data]
    intelligence --> weather[Get weather from MCP server]
    intelligence --> poi[Get places from MCP server]
    weather --> scope[Weather and places in shared state]
    poi --> scope
    scope --> check\{Responses valid?}
    check -->|Yes| research[Itinerary and vehicle research]
    check -->|No| failure[Destination data error]
    research --> review[Vehicle review and cost estimate]
```

## MCP tools as workflow agents

An MCP client is the connection to an MCP server. With [`@McpToolBox`](https://docs.quarkiverse.io/quarkus-langchain4j/dev/mcp.html#_using_mcp_tools_in_ai_services), a client makes the server's tools available to an AI service, and the model decides whether to call one while generating a response.

`@McpClientAgent` lets a workflow treat a remote MCP tool as one of its agents. The workflow supplies the arguments, calls the tool at a defined point, and saves the result for later steps. For required lookups, this ensures the tool runs before later steps without an extra model call to fetch the data.

## Preparing the working copy

The Trip Intelligence MCP server lives in its own companion directory, `section-3/step-04-mcp-server`, and runs on port 8085 alongside the trip planner on port 8080. A container runtime (Docker or Podman) is needed so Dev Services can start PostgreSQL for the MCP server.

#### Option 1: Continue from Step 03

<mark>Keep working in your Step 03 working copy for the trip planner and apply the changes below.</mark> You can run the companion MCP server directly from `section-3/step-04-mcp-server` (or create your own copy if you want to experiment with its tools).

#### Option 2: Follow the completed Step 04 project

<mark>Copy `section-3/step-04` to a working directory and open that copy. Apply your model-provider settings.</mark> The code changes below are already included, so you can follow along and join the hands-on route at [Running the demo](#running-the-demo).

## Inspecting the companion MCP server

The companion project in `section-3/step-04-mcp-server` exposes two tools: `getWeatherForecast` and `getPointsOfInterest`. Points of interest are stored in a PostgreSQL database provided automatically by Dev Services and loaded from `import.sql` at startup. The weather tool returns fixed scenario data so the workshop behaves the same for everyone.

### The PointOfInterest entity

Points of interest are modeled as a JPA entity using Panache in `section-3/step-04-mcp-server`:

**PointOfInterest.java**
```java
{snippet:insert("section-3/step-04-mcp-server/src/main/java/com/tripplanner/mcp/model/PointOfInterest.java")}
```

The `import.sql` file seeds the database with POI data for several cities (Rome, Barcelona, Florence, Madrid, Paris, Antwerp), each with entries for family, adventure, and business trip types.

### The tool class

`TripIntelligenceTools` exposes both lookups as MCP tools:

**TripIntelligenceTools.java**
```java
{snippet:insert("section-3/step-04-mcp-server/src/main/java/com/tripplanner/mcp/TripIntelligenceTools.java")}
```

`@Tool` and `@ToolArg` come from `quarkus-mcp-server-http` and describe each tool to any MCP client that connects:

- `getWeatherForecast` picks its response from a configurable scenario, `sunny` by default. The other scenarios are `severe-weather`, `empty-poi`, `malformed-response`, and `timeout`. Start the server with `-Dquarkus.profile=<name>` to switch to one and see how the trip planner copes.
- `getPointsOfInterest` uses Panache's `list()` to filter by destination and trip type, and wraps the result in a `PoiCatalog` record. The MCP server serializes that record to JSON on its own.

Both tools throw `IllegalArgumentException` for blank or out-of-range input, which reaches the MCP client as a tool error.

The server's `application.properties` sets port 8085 to avoid conflicting with the trip planner on port 8080:

**application.properties**
```properties
{snippet:insert("section-3/step-04-mcp-server/src/main/resources/application.properties")}
```

## Connecting the trip planner to the MCP server

The trip planner needs a named MCP client so its new agents know which server to call, plus the `langchain4j-agentic-mcp` module that provides `@McpClientAgent`. The `tripIntelligence` client uses Streamable HTTP to reach the server on port 8085.

<mark>In your trip planner working copy, add the MCP client extension and the agentic MCP dependency to `pom.xml`:</mark>

**pom.xml (MCP dependencies)**
```xml
<dependency>
    <groupId>dev.langchain4j</groupId>
    <artifactId>langchain4j-agentic</artifactId>
</dependency>
<dependency>
    <groupId>dev.langchain4j</groupId>
    <artifactId>langchain4j-agentic-mcp</artifactId>
</dependency>
<dependency>
    <groupId>io.quarkiverse.langchain4j</groupId>
    <artifactId>quarkus-langchain4j-mcp</artifactId>
</dependency>
```

<mark>Add the MCP client configuration to `src/main/resources/application.properties`:</mark>

**src/main/resources/application.properties (MCP client)**
```properties
{snippet:insert("section-3/step-04/src/main/resources/application.properties:16", "19")}
```

The client name `tripIntelligence` selects this connection in both MCP agent interfaces.

## Creating the weather and points-of-interest agents

`WeatherAgent` calls `getWeatherForecast` with the destination and trip dates, while `PointsOfInterestAgent` calls `getPointsOfInterest` with the destination and trip type.

<mark>Create `src/main/java/com/tripplanner/agentic/agents/WeatherAgent.java`:</mark>

**WeatherAgent.java**
```java
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/agentic/agents/WeatherAgent.java")}
```

<mark>Create `src/main/java/com/tripplanner/agentic/agents/PointsOfInterestAgent.java`:</mark>

**PointsOfInterestAgent.java**
```java
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/agentic/agents/PointsOfInterestAgent.java")}
```

Both interfaces use `@McpClientName("tripIntelligence")` to reach the server. Their JSON responses are saved under `weather` and `pointsOfInterest`, ready for the next workflow phase.

## Wiring the DestinationIntelligence phase

`DestinationIntelligence` runs the two MCP agents in parallel at the start of each trip. Their JSON results enter the shared scope, where `DestinationEvidence` checks them before the research agents use them. An invalid response throws `TripIntelligenceException` so planning stops instead of passing bad destination data to the model.

<mark>Create `src/main/java/com/tripplanner/model/TripIntelligenceException.java`:</mark>

**TripIntelligenceException.java**
```java
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/model/TripIntelligenceException.java")}
```

<mark>Create `src/main/java/com/tripplanner/agentic/workflow/DestinationIntelligence.java`:</mark>

**DestinationIntelligence.java**
```java
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/agentic/workflow/DestinationIntelligence.java")}
```

The `@Output` method validates the two results and combines them after both calls finish. Its `intelligenceComplete` output lets `TripPlannerSystem` continue to research, while the weather and places remain available under their own scope keys.

`DestinationEvidence.validate()` parses the JSON into records that mirror the server's weather and points-of-interest types, then checks three conditions:

- Every required field is present.
- The numbers are sensible.
- The response is about the destination we asked for.

<mark>Create `src/main/java/com/tripplanner/agentic/workflow/DestinationEvidence.java`:</mark>

**DestinationEvidence.java**
```java
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/agentic/workflow/DestinationEvidence.java")}
```

<mark>Open `src/main/java/com/tripplanner/resource/GuardrailExceptionMapper.java`, import `TripIntelligenceException`, make `ErrorResponse` `public`, and add the highlighted `TripIntelligenceException` check inside the loop:</mark>

**GuardrailExceptionMapper.java (destination data failure mapping)**
```java hl_lines="6-10"
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/resource/GuardrailExceptionMapper.java:24", "38")}
```

Returning HTTP 502 with error code `intelligence_unavailable` lets the frontend tell the customer that the destination data service failed rather than showing a generic error.

<mark>Update `src/main/java/com/tripplanner/agentic/workflow/TripPlannerSystem.java` to insert `DestinationIntelligence` as the first step:</mark>

**TripPlannerSystem.java (updated subAgents)**
```java hl_lines="4"
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/agentic/workflow/TripPlannerSystem.java:12", "19")}
```

## Enriching AI agent prompts

With weather and POI data now in the scope, the AI agents can reference it.

<mark>Update `src/main/java/com/tripplanner/agentic/agents/ItineraryPlannerAgent.java` to accept `weather` and `pointsOfInterest` parameters and use them in the prompt:</mark>

**ItineraryPlannerAgent.java**
```java hl_lines="18-19 27-32 42-44"
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/agentic/agents/ItineraryPlannerAgent.java")}
```

<mark>Update `src/main/java/com/tripplanner/agentic/agents/VehicleAdvisorAgent.java` to accept a `weather` parameter:</mark>

**VehicleAdvisorAgent.java**
```java hl_lines="16-17 23-26 36-37"
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/agentic/agents/VehicleAdvisorAgent.java")}
```

<mark>Update `src/main/java/com/tripplanner/agentic/workflow/ResearchPhase.java` to pass the new parameters through:</mark>

**ResearchPhase.java**
```java hl_lines="22-24"
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/agentic/workflow/ResearchPhase.java")}
```

## Tightening the request validation

In Step 02, the Duration field accepted any number so you could trigger the rental tool's input guardrail with something outside 1 to 30 days. Now the MCP server has its own limit, because `getWeatherForecast` only accepts trips of up to 30 days. A longer trip would fail at the MCP tool call instead of giving the customer a clear validation message.

<mark>Open `src/main/java/com/tripplanner/resource/TripPlannerResource.java` and update the highlighted lines to validate the request before calling `tripPlannerSystem`:</mark>

**TripPlannerResource.java**
```java hl_lines="12 15 18 26-28 38 41-53"
{snippet:insert("section-3/step-04/src/main/java/com/tripplanner/resource/TripPlannerResource.java")}
```

Anything outside 1 to 30 days now gets HTTP 400 with a clear message on the form before the workflow starts. The Step 02 guardrail still protects the rental tool's arguments, while this check protects the MCP call upstream.

## Running the demo

The two applications run side by side. <mark>Start the companion MCP server first, in its own terminal from the repository root:</mark>

#### Linux / macOS

```bash
cd section-3/step-04-mcp-server
./mvnw quarkus:dev
```

#### Windows

```cmd
cd section-3\step-04-mcp-server
.\mvnw.cmd quarkus:dev
```

<mark>Then start the trip planner from your working copy in a second terminal:</mark>

#### Linux / macOS

```bash
./mvnw quarkus:dev
```

#### Windows

```cmd
.\mvnw.cmd quarkus:dev
```

<mark>Open [http://localhost:8080](http://localhost:8080) and generate a 5-day family trip to `Barcelona`.</mark> Look for the weather in the vehicle recommendation and for places from `import.sql`, such as Barcelona Science Museum or Barcelona Central Park, in the itinerary. The model may choose which places to include, so a particular name is not guaranteed. The database lookup matches the city name as written, so `barcelona` in lowercase or an unseeded city returns an empty list.

![A five-day family trip to Barcelona whose vehicle recommendation mentions the sunny forecast and whose itinerary includes seeded points of interest](../../images/section-3-step-06-weather-itinerary.png)

After viewing the plan, <mark>open the Dev UI, click **Executions** on the LangChain4j Agentic card, and expand the latest run.</mark> The `DestinationIntelligence` phase appears as `fetchIntelligence` before the research agents. Its `getWeatherForecast` and `getPointsOfInterest` children are ACTION rows for direct MCP calls. Inspect their results to see which weather and places were supplied before the AI agents wrote the plan.

![Dev UI Executions for planTrip, with fetchIntelligence running the two MCP tool calls as ACTION rows before the research, vehicle review and cost estimation agents](../../images/section-3-step-06-devui-executions.png)

## What's next?

The trip planner now checks the weather and local attractions before any model writes an itinerary, and the workflow itself decides when those MCP tools run. In Step 05, we'll evaluate whether changes to prompts, skills, or models actually produce good plans, using an evaluation harness and traces in Langfuse.

[Continue to Step 05 - Testing, Evaluation, and Observability](../step-05/)

## Troubleshooting

<details class="warning">
<summary>Connection refused when generating a trip plan</summary>

Make sure `section-3/step-04-mcp-server` is running on port 8085. The MCP client connects lazily on the first tool call, so the trip planner starts without the MCP server, and the first trip plan request fails if port 8085 is unreachable.

</details>


<details class="warning">
<summary>Unsatisfied dependency for McpClient</summary>

Verify that `quarkus-langchain4j-mcp` is in the trip planner's `pom.xml` dependencies and that the `tripIntelligence` name in `application.properties` matches the `@McpClientName` qualifier.

</details>


<details class="warning">
<summary>Trip plan fails with intelligence_unavailable</summary>

The MCP server returned data the trip planner could not validate. Check that the MCP server is running the default `sunny` scenario and that its database was seeded. If you started the server with a test profile such as `malformed-response` or `timeout`, restart it without that profile.

</details>
