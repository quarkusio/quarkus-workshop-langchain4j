# Step 06: Event-driven approval with Quarkus Flow

This workshop step wraps the Step 05 planning pipeline in a Quarkus Flow workflow. Kafka carries CloudEvents that start planning, request a customer decision, and report confirmation, rejection, or failure. The initial HTTP request waits for planning, while the later approval wait does not keep that request open.

The planning pipeline keeps destination intelligence via `@McpClientAgent`, parallel vehicle and itinerary research, the vehicle review loop, and cost estimation with the guarded rental-pricing tool. Booking is simulated: the adapter generates a `MOS-...` reference without contacting inventory or reserving a vehicle.

## Run

Use Java 21 or higher, set `OPENAI_API_KEY` (or configure your chosen model provider), and start Docker or Podman for Dev Services. Start the companion MCP server (`../step-04-mcp-server`) on port 8085 first so destination intelligence calls succeed:

```bash
cd ../step-04-mcp-server
./mvnw quarkus:dev
```

Then start the trip planner:

```bash
./mvnw quarkus:dev
```

On Windows, use `mvnw.cmd quarkus:dev`. Open http://localhost:8080 and http://localhost:8080/q/dev for the application and Dev UI. This step keeps the runtime `VehicleBudgetJudge` guardrail from Step 05 and omits the Langfuse and OpenTelemetry tracing extensions so dev mode only starts Kafka here.

The store and waiting workflows are in memory. Refreshing the browser while the application remains running restores the latest trip with its original request and identifier. Application restarts lose both; Step 07 adds PostgreSQL persistence.

## APIs

- `POST /trip/plan` registers a `requestId`, emits `com.tripplanner.trip.requested`, and waits for that request's outcome. HTTP 200 returns a `TripPlanStatus` envelope (`requestId`, `instanceId`, `request`, `status`, `plan`, `confirmation`, `error`, `message`) with `awaiting_approval` when ready.
- `PUT /trip/approve` accepts `{ "instanceId": "...", "status": "approved", "feedback": "" }` (or `rejected`) and returns HTTP 202 with `decision_submitted`.
- `GET /trip/plan/status?instanceId=...` (or `requestId=...`) reads a trip's current envelope.
- `GET /trip/plan/latest` returns the latest registered trip, or HTTP 204 when the store is empty.

## Verification

Run the default Step 06 suite:

```bash
./mvnw test
```

Surefire runs `TripPlannerFlowTest` and `TripPlanStoreLifecycleTest` with in-memory messaging and a mocked adapter (no API key, live model, Kafka, or MCP server required).

For the supplied frontend tests:

```bash
npm install --no-save --package-lock=false playwright
npx playwright install chromium
node --test src/test/frontend/app.test.cjs
```

## Guides

- [Quarkus Flow](https://quarkiverse.github.io/quarkiverse-docs/quarkus-flow/dev/index.html)
- [Quarkus Kafka messaging](https://quarkus.io/guides/kafka)
- [Kafka Dev Services](https://quarkus.io/guides/kafka-dev-services)
- [CloudEvents](https://cloudevents.io/)
