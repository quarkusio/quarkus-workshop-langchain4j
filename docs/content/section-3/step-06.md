---
title: "Step 6 - Event-Driven Agentic Workflows with Quarkus Flow"
layout: page
content-toc: true
---
# Step 06 - Event-Driven Agentic Workflows with Quarkus Flow

The trip planner now checks destination weather and attractions over MCP, enforces guardrails, refines vehicles with an evaluator loop, and has an evaluation suite to catch regressions. A customer still needs time to read the itinerary before agreeing to a booking, though, and keeping the planning request open while they decide would tie approval to a long-lived HTTP connection. (Miles of Smiles management did suggest a 30-second countdown timer to "encourage decisiveness". It was vetoed.)

[Quarkus Flow](https://quarkiverse.github.io/quarkiverse-docs/quarkus-flow/dev/index.html) lets the workflow pause after generating a plan and release its thread while the customer decides. It uses Kafka to carry the request and decision as [CloudEvents](https://cloudevents.io/), so approval can arrive in a separate HTTP request and resume the matching workflow.

By the end of the exercise, the customer can refresh the browser, return to the same pending trip with its original request details, and approve or reject it.

## Keeping track of in-flight workflows

When a customer creates a trip, the workflow runs the same planning pipeline as before, then publishes the plan as a CloudEvent onto a Kafka topic and waits for the customer to decide. That decision might arrive a minute later or after lunch. When it comes in, Flow resumes the matching customer's workflow from where it paused, finalizes the trip, and publishes the confirmation.

```mermaid
flowchart TD
    request[Trip requested] --> planning[Generate trip plan]
    planning -->|Plan ready| publish[Publish plan for approval]
    planning -->|Failure| failed[Publish failure]
    publish --> wait[Wait for matching decision]
    wait --> decision\{Approved?}
    decision -->|Yes| booking[Simulate booking]
    decision -->|No| rejected[Publish rejection]
    booking -->|Success| confirmed[Publish simulated confirmation]
    booking -->|Failure| failed
```

A CloudEvent carries the trip details as its `data` and uses attributes such as `type`, `source`, and `id` to identify the event. Kafka transports these events between the application and Flow.

## Starting from the Step 06 project

This chapter starts from the completed Step 06 project instead of your Step 05 working copy. Moving from a synchronous REST call to an event-driven workflow touches the build, the configuration, both REST resources, and several new classes, and most of those changes are wiring that carries events between the REST API and the workflow. Starting from the finished project lets us concentrate on how Flow starts, pauses, and resumes a trip, while the rest of this page walks through every change from Step 05.

> [!NOTE]
> **Container Runtime and MCP Server Needed**
> Kafka runs through [Dev Services](https://quarkus.io/guides/dev-services), so Docker or Podman must be running for this and the next chapter (check the [requirements page](../../requirements/) for installation instructions). Keep the companion `section-3/step-04-mcp-server` running on port 8085 as well so destination lookups succeed during planning. Steps 06 and 07 keep the runtime `VehicleBudgetJudge` guardrail from Step 05, while omitting the Langfuse and OpenTelemetry tracing dependencies so dev mode stays focused on Kafka and PostgreSQL without launching the Langfuse container stack.

<mark>Copy `section-3/step-06` to a working directory outside the step folders and open that copy in your IDE.</mark> All paths and commands below refer to this working copy.

The agents, MCP destination intelligence, guardrails (including the budget judge), skills, and browser page are the same as in Step 05. What has changed in this step is how a request reaches that pipeline and how its result gets back to the customer:

```mermaid
flowchart LR
    browser[Browser] -->|"POST /trip/plan"| planApi[Planning API]
    browser -->|"PUT /trip/approve"| approvalApi[Approval API]
    planApi -->|Trip requested| flowIn[(flow-in topic)]
    approvalApi -->|Decision| flowIn
    flowIn --> workflow[Trip planner workflow]
    workflow -->|Plan and outcome| flowOut[(flow-out topic)]
    flowOut --> store[Trip plan store]
    store -->|Status| planApi
```

The planning and approval APIs publish requests and decisions to `flow-in`. Flow publishes the plan and final outcome to `flow-out`, where the trip plan store records them so the planning API can return the current status to the browser.

## Connecting Flow to Kafka

To enable Quarkus Flow, its messaging and LangChain4j integrations, and the Kafka connector, `pom.xml` imports the Quarkus Flow BOM and adds four dependencies.

**pom.xml (Flow BOM)**
```xml
{snippet:insert("section-3/step-06/pom.xml:38", "44")}
```

**pom.xml (Flow and Kafka dependencies)**
```xml
{snippet:insert("section-3/step-06/pom.xml:85", "100")}
```

Next, `application.properties` configures Quarkus Flow to use Kafka, names the topics for sending and receiving Flow messages, and sets the message serializers.

**application.properties (Flow and messaging)**
```properties
{snippet:insert("section-3/step-06/src/main/resources/application.properties:33", "56")}
```

The application sends requests and decisions through `flow-in-producer` to the `flow-in` topic, where Flow reads them. Plans and final outcomes travel back through `flow-out` to the application's `flow-out-consumer`, which records them for the browser.

## Sending the trip request as an event

In Step 05, `planTrip()` called the planning agents and returned their plan directly. Now the REST endpoint starts a workflow instead. After validating the request, it stores the trip and creates a `PlanningRequest` containing the trip details and a request ID. It then publishes that request as a `com.tripplanner.trip.requested` CloudEvent, which Flow consumes to start a workflow instance and generate the plan.

```mermaid
flowchart TD
    trip[Trip details] --> register[Store assigns request ID]
    register --> data[Event data: request ID and trip details]
    attributes[CloudEvent attributes: type, source, id] --> event[Trip requested CloudEvent]
    data --> event
    event --> topic[flow-in topic]
    topic --> flow[Flow starts the workflow]
```

**TripPlannerResource.java (planTrip)**
```java hl_lines="7-13 15 23"
{snippet:insert("section-3/step-06/src/main/java/com/tripplanner/resource/TripPlannerResource.java:40", "75")}
```

`register()` returns the trip details and new ID as a `PlanningRequest`. The emitter sends it through `flow-in-producer` with CloudEvent metadata, and the event type starts a Flow instance. `awaitPlan()` then waits for the store to receive a plan or failure, for at most `trip.planning.timeout`.

The request still waits for the plan, because the customer needs it on screen, and returns as soon as the workflow pauses for approval. Its response body is now a `TripPlanStatus`, which wraps the plan together with the workflow identifiers.

The resource also adds two endpoints. `GET /trip/plan/status` looks up a trip by either identifier, and `GET /trip/plan/latest` returns the most recent trip, which is how the browser restores a pending trip after a refresh.

## Starting and resuming the workflow

Once Flow starts the workflow, `TripPlannerFlowAdapter` connects it to the existing planning pipeline. It passes the trip details to `TripPlannerSystem` during planning and creates a simulated booking confirmation after approval, while the workflow controls when those calls happen and publishes the results.

**TripPlannerFlowAdapter.java (adapter methods)**
```java
{snippet:insert("section-3/step-06/src/main/java/com/tripplanner/agentic/flow/TripPlannerFlowAdapter.java:19", "34")}
```

The workflow itself publishes the generated plan and waits for the customer's decision before continuing. Its `descriptor()` method connects the incoming trip event to the planning task, the approval wait, and the final outcome events.

<mark>Open `src/main/java/com/tripplanner/agentic/flow/TripPlannerFlow.java` and find the `descriptor()` method:</mark>

**TripPlannerFlow.java (workflow definition)**
```java
{snippet:insert("section-3/step-06/src/main/java/com/tripplanner/agentic/flow/TripPlannerFlow.java:32", "57")}
```

The definition reads top to bottom, one call per stage of the trip:

- `schedule()` starts a new workflow instance for every `com.tripplanner.trip.requested` event.
- `withInstanceId()` hands the instance identifier to the planning task, so it can tie the workflow to the original request.
- `switchWhenOrElse()` sends a failed plan straight to `publishFailure` and skips approval.
- `emitJson()` publishes the plan as `com.tripplanner.trip.approval.requested`.
- `listen()` pauses the workflow until a `com.tripplanner.trip.approval.done` event arrives. Its `.envelope(this::matchesDecision)` filter ignores an event with the wrong `flowinstanceid`, a mismatched decision, or an unreadable payload, and the workflow keeps waiting.
- `switchCase()` publishes the confirmation, rejection, or failure. `END` stops each outcome from running into the next one.

A rejection goes straight to `publishRejection` and ends the workflow, so only an approved trip reaches the booking adapter. Every planning request starts its own workflow instance, and several trips can wait for a decision at the same time.

The three helper methods below `descriptor()` are the tasks the workflow runs. `plan()` binds the instance to its request in the store before calling the adapter, `resolveDecision()` checks the decision and finalizes the booking, and `matchesDecision()` is the `listen()` filter.

<details class="info">
<summary>Complete Flow class</summary>

The complete source includes the imports, the injected adapter, store, and `ObjectMapper`, and all three helper methods.

**TripPlannerFlow.java**
```java
{snippet:insert("section-3/step-06/src/main/java/com/tripplanner/agentic/flow/TripPlannerFlow.java")}
```

The `matchesDecision()` helper reads the instance extension and deserializes the decision with the injected mapper before checking the store. It keeps both checks in a single envelope predicate. Adding `dataAs()` after an instance-envelope filter would replace that predicate in this DSL instead of combining the checks.

</details>


## Handling failures outside the REST call

Previously, MCP, quality, and guardrail exceptions happened during the REST call, where `GuardrailExceptionMapper` turned them into HTTP responses. Planning now runs inside the workflow after the REST endpoint publishes the request, so `GuardrailExceptionMapper` is removed and failures travel back through the workflow events instead.

During planning or booking, the workflow catches failures and publishes a failed `TripPlanStatus`. `TripError.from()` maps `TripIntelligenceException`, `TripQualityException`, and `GuardrailException` to safe messages and HTTP status codes, and the store records the result for the browser. If booking fails, the plan the customer reviewed stays available.

## Keeping the result attached to its request

The API needs a `requestId` to track the trip as soon as the HTTP request arrives. Flow assigns an `instanceId` when it starts the workflow. The REST resource publishes the request ID with the original `TripRequest` in `com.tripplanner.trip.requested`, and the store links it to the new instance ID so later events and browser requests refer to the same trip.

The `TripPlanStatus` record carries the trip details and current outcome in both API responses and workflow events.

**TripPlanStatus.java**
```java
{snippet:insert("section-3/step-06/src/main/java/com/tripplanner/model/TripPlanStatus.java")}
```

Along with both identifiers, the record carries:

- `request` and `plan`, the original trip details and the generated plan, which let the browser restore the trip after a refresh.
- `status`, the current state.
- `confirmation` once booking completes, or `error` and `message` when something fails.

The `status` field follows the trip from planning through the customer's decision:

```mermaid
stateDiagram-v2
    [*] --> planning
    planning --> awaiting_approval: plan ready
    planning --> failed: planning failed
    awaiting_approval --> decision_submitted: customer decides
    decision_submitted --> confirmed: approved and booked
    decision_submitted --> rejected: rejected
    decision_submitted --> failed: booking failed
```

When a workflow task fails, `failed()` moves the trip to `failed` without discarding a generated plan. If the HTTP wait times out, `withError()` adds a message to the response without changing the status, because the workflow may still finish.

`TripPlanStore` keeps every trip in memory so the REST API can return the status recorded from workflow events. It maps each `requestId` to the trip's current status and each workflow `instanceId` back to its `requestId`. It also holds the decision submitted for each waiting instance and remembers the most recent request for `/trip/plan/latest`.

**TripPlanStore.java (in-memory state)**
```java
{snippet:insert("section-3/step-06/src/main/java/com/tripplanner/agentic/flow/TripPlanStore.java:30", "46")}
```

`register()` creates the entry when the planning request arrives, and `bind()` links the Flow instance to it when the workflow's `plan()` task starts.

The workflow's events come back to the store on `flow-out-consumer`. Each event type published by an `emitJson()` task maps to a trip state, and the `flowinstanceid` extension, which Flow adds to every event it publishes, says which instance sent it.

**TripPlanStore.java (outcome consumer)**
```java
{snippet:insert("section-3/step-06/src/main/java/com/tripplanner/agentic/flow/TripPlanStore.java:62", "81")}
```

The store checks every incoming event before recording it. `accept()` makes sure the workflow identifier matches a registered request and that the trip is in the right state, so a stale approval request for a rejected trip is ignored and the trip stays rejected. Once an outcome is accepted, the store wakes the `awaitPlan()` call in the waiting planning request. A workflow that fails while publishing its outcome has no event to send, so the store also implements Flow's `WorkflowExecutionListener` and handles `WorkflowFailedEvent` in `onWorkflowFailed()`. When a workflow fails, the store records a safe failure for that request and keeps any plan the customer already reviewed.

## Resuming with the customer's decision

The approval endpoint is new in this step. `TripApprovalResource` accepts `PUT /trip/approve` with the workflow's `instanceId` and a status of `approved` or `rejected`. It first asks the store to record the decision, which accepts it only for a trip that is waiting for a decision, and then publishes the decision for Flow.

**TripApprovalResource.java (publishing the decision)**
```java hl_lines="6 8"
{snippet:insert("section-3/step-06/src/main/java/com/tripplanner/resource/TripApprovalResource.java:46", "66")}
```

The event type `com.tripplanner.trip.approval.done` is the one the workflow's `listen()` step waits for. The `flowinstanceid` extension names the instance the customer is deciding on, and `matchesDecision()` compares it with the waiting workflow, so each decision resumes the workflow it was made for. The endpoint answers with HTTP 202 as soon as the event is sent, because the workflow finishes the booking afterwards.

```mermaid
sequenceDiagram
    participant Browser
    participant API as REST and in-memory store
    participant Flow as Flow via Kafka
    Browser->>API: POST trip details
    API->>Flow: Trip requested with request ID
    Flow->>Flow: Bind instance ID and generate plan
    Flow-->>API: Approval requested with both IDs and plan
    API-->>Browser: Plan and instance ID
    Note over Browser,Flow: HTTP request finished, workflow waiting
    Browser->>API: Refresh and GET latest
    API-->>Browser: Same request, plan and instance ID
    Browser->>API: PUT decision for instance ID
    API->>Flow: Decision event with instance extension
    API-->>Browser: 202 decision_submitted
    Flow-->>API: Confirmed, rejected or failed event
    Browser->>API: GET status for instance ID
    API-->>Browser: Recorded outcome with reviewed plan
```

The browser shows the workflow identifier so you can compare it with the CloudEvents later. The page shows `decision_submitted` and keeps polling `GET /trip/plan/status` until the backend reports `confirmed`, `rejected`, or `failed`.

<details class="info">
<summary>Validation, timeouts, and error responses</summary>

`PUT /trip/approve` needs a nonblank `instanceId` and a `status` of `approved` or `rejected`. An invalid decision returns HTTP 400, an unknown trip 404, and a trip in any other state 409, so only decisions for a trip awaiting approval reach Kafka.

</details>


## Trying it out: following a trip through the running application

Make sure `section-3/step-04-mcp-server` is still running on port 8085 in a separate terminal (`./mvnw quarkus:dev` inside `section-3/step-04-mcp-server`).

<mark>Start dev mode from your Step 06 working copy with `./mvnw quarkus:dev` (`.\mvnw.cmd quarkus:dev` on Windows), then open [http://localhost:8080](http://localhost:8080).</mark>

<mark>Generate a trip with a future start date and note its workflow identifier.</mark> A family trip to `Barcelona` or the `California` coast for seven days and four travelers works well here.

The page shows the generated plan and offers **Approve Trip** and **Reject Trip**. The workflow identifier above the itinerary identifies this trip when you inspect its events later.

![A generated seven-day trip awaiting approval, with its workflow identifier above the itinerary](../../images/section-3-step-04-awaiting-approval.png)

<mark>Refresh the browser without restarting the application. Compare the restored workflow identifier and plan with the ones you noted, and check the original destination, start date, duration, travelers, budget, and preferences in the restored form or `/trip/plan/latest` response.</mark> The same pending trip comes back from the store, with the plan the agents already generated.

### Approving the pending trip

<mark>Click **Approve Trip**.</mark> The plan stays visible while the decision is submitted and the simulated booking finishes. The page then shows `confirmed` with a `MOS-...` booking reference. The booking is simulated, much to the disappointment of the sales team, who were hoping to see real reservations.

![The same workflow after approval, showing a simulated booking reference](../../images/section-3-step-04-confirmed.png)

### Rejecting a different trip

<mark>Generate another trip, note its new workflow identifier, and click **Reject Trip**.</mark> The page briefly shows `decision_submitted`, then reports `rejected` while keeping the plan visible.

<mark>Refresh the browser and confirm that this trip remains rejected with its plan still visible.</mark>

![A different workflow with its rejection recorded and the reviewed plan still visible](../../images/section-3-step-04-rejected.png)

### Inspecting the workflow and events

Now let's open the Dev UI to inspect the workflow and its Kafka messages.

<mark>Open the Dev UI at [http://localhost:8080/q/dev-ui](http://localhost:8080/q/dev-ui). Click the **Quarkus Workflows** card and select **Workflows**.</mark> Inspect `trip-planner-flow`. Its diagram shows the planning task, the approval publication, the wait, and the outcome branches.

![Quarkus Flow Dev UI diagram of trip-planner-flow, from planTrip through the approval wait to the confirmation, rejection, and failure branches](../../images/section-3-step-04-flow-diagram.png)

<mark>Go back to the main Dev UI page and open **Apache Kafka Client > Topics**.</mark> Inspect `flow-in`. Find the `com.tripplanner.trip.requested` and `com.tripplanner.trip.approval.done` events for the approved trip. The first has the request ID and original trip details in its payload, while the second has the workflow identifier in its `ce_flowinstanceid` header and decision payload.

Inspect `flow-out` and <mark>click the approved trip's `com.tripplanner.trip.approval.requested` and `com.tripplanner.booking.finalized` messages to open their values and headers.</mark> Compare their `ce_flowinstanceid` headers with the workflow identifier you noted in the browser. Kafka carries CloudEvent attributes as `ce_` headers, so both messages should name the same instance. Their payloads contain the plan and original request, while `ce_flowtaskid` identifies the publishing task.

![The booking.finalized event on flow-out, with the status envelope as its value and the CloudEvent headers, including ce_flowinstanceid and ce_type](../../images/section-3-step-04-kafka-flow-out.png)

<mark>Find the rejected trip's messages in `flow-out` using its workflow identifier.</mark> Its events should end with `com.tripplanner.trip.rejected`, with no booking confirmation for that instance.

## What's next?

The customer can now leave a plan awaiting approval and return after a browser refresh, with a decision event resuming the matching workflow. In Step 07, we'll persist workflow and trip state in PostgreSQL so the same journey survives an application restart.

[Continue to Step 07 - Resilient Agentic Workflows with Persistence](../step-07/)
