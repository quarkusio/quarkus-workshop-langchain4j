---
title: "Step 8 - Using remote agents (A2A)"
layout: page
content-toc: true
---
# Step 08 - Using Remote Agents (A2A)

## New Requirement: Distributing the Pricing Service

In the previous steps, you built a complete disposition system with the Supervisor Pattern (Step 4), Human-in-the-Loop approval (Step 5), and multimodal image analysis that enriches rental feedback with visual observations from car photos (Step 6). The system works well, but the Miles of Smiles management team has a new architectural requirement:

**The vehicle pricing logic needs to be maintained by a separate team and run as an independent service.**

This is a common real-world scenario where:

1. **Different teams own different capabilities**: The pricing team has specialized expertise in vehicle valuations and wants to maintain their own service
2. **The service needs to be reusable**: Multiple client applications (not just car management) might need pricing estimates
3. **Independent scaling is required**: The pricing service might need different resources than the main application

You'll learn how to convert the local `PricingAgent` into a remote service using the [**Agent-to-Agent (A2A) protocol**](https://a2a-protocol.org/).

---

## What You'll Learn

In this step, you will:

- Understand the [**Agent-to-Agent (A2A) protocol**](https://a2a-protocol.org/) for distributed agent communication
- **Convert** the local `PricingAgent` into a remote A2A service
- Build a **client agent** that connects to remote A2A agents using `@A2AClientAgent`
- Create an **A2A server** that exposes an AI agent as a remote service
- Learn about **AgentCard**, **AgentExecutor**, and **AgentEmitter** components from the A2A SDK
- Understand the difference between **Tasks** and **Messages** in A2A protocol
- Run **multiple Quarkus applications** that communicate via A2A
- Recover from an unavailable remote agent with an **`@ErrorHandler`**
- See the architectural trade-offs: lose Supervisor Pattern sophistication, gain distribution benefits

> [!NOTE]
>
> At the moment the A2A integration is quite low-level and requires some boilerplate code.
> The Quarkus LangChain4j team is working on higher-level abstractions to simplify A2A usage in future releases.

---

## Understanding the A2A Protocol

The [**Agent-to-Agent (A2A) protocol**](https://a2a-protocol.org/) is an open protocol for AI agents to communicate across different systems and platforms.

### Why A2A?

- **Separation of concerns**: Different teams can develop specialized agents independently
- **Scalability**: Distribute agent workload across multiple systems
- **Reusability**: One agent can serve multiple client applications
- **Technology independence**: Agents can be implemented in different languages/frameworks

### A2A Architecture

```mermaid
graph LR
    subgraph "Quarkus Runtime 1: Car Management System"
        W["CarProcessingWorkflow"]
        PA["PricingAgent<br/>@A2AClientAgent"]
        W --> PA
    end

    subgraph "A2A Protocol Layer"
        AP["JSON-RPC over HTTP"]
    end

    subgraph "Quarkus Runtime 2: Pricing Service"
        AC["AgentCard<br/>Agent Metadata"]
        AE["AgentExecutor<br/>Request Handler"]
        PAI["PricingAgent<br/>AI Service"]

        AC -.describes.-> PAI
        AE --> PAI
    end

    PA -->|"A2A Request"| AP
    AP -->|"A2A Response"| PA
    AP <-->|"JSON-RPC"| AE

```

**The Flow:**

1. **Client agent** (`PricingAgent` with `@A2AClientAgent`) sends a request to the remote agent
2. **A2A Protocol Layer** ([JSON-RPC](https://www.jsonrpc.org/)) transports the request over HTTP
3. **AgentCard** describes the remote agent's capabilities (skills, inputs, outputs)
4. **AgentExecutor** receives the request and orchestrates the execution
5. **Remote AI agent** (`PricingAgent` AI service) processes the request
6. Response flows back through the same path

> [!NOTE]
> **Additional A2A Info**
> For more information about the A2A protocol and the actors involved, see the [A2A documentation](https://a2a-protocol.org/latest/topics/key-concepts/#core-actors-in-a2a-interactions). 

---

## Understanding Tasks vs. Messages

The A2A protocol distinguishes between [two types of interactions](https://a2a-protocol.org/latest/topics/life-of-a-task/):

| Concept | Description | Use Case |
|---------|-------------|----------|
| **Task** | A long-running job with a defined goal and tracked state | "Estimate the market value of this vehicle" |
| **Message** | A single conversational exchange with no tracked state | Chat messages, quick questions |

In this step, we'll use **Tasks** because vehicle pricing is a discrete job with a clear objective.

**Task Lifecycle:**

```mermaid
sequenceDiagram
    participant Client as Client Agent
    participant Server as A2A Server
    participant Executor as AgentExecutor
    participant AI as AI Agent

    Client->>Server: Create Task (POST /tasks)
    Server->>Executor: Call execute() with an AgentEmitter
    Executor->>AI: Execute with input
    AI->>AI: Process and use tools
    AI->>Executor: Return result
    Executor->>Server: Update task status
    Server->>Client: Task result
```

---

## What Are We Going to Build?

We'll convert Step 5's architecture to use a remote pricing agent:

1. **Keep all HITL features**: DispositionProposalAgent, HumanApprovalAgent, value-based routing, approval workflow — all carried forward from Step 5
2. **Keep DispositionAgent local**: Disposition logic stays in the main application (same as Step 5)
3. **Convert PricingAgent to A2A Client**: Changes from local agent to remote A2A client
4. **Create Remote A2A Server**: A separate Quarkus application exposing the pricing service

**The Complete Architecture:**

```mermaid
graph TD
    subgraph "Main Application (localhost:8080)"
        R["Rental/Cleaning/Maintenance Returns"]
        FW["FeedbackAnalysisWorkflow<br/>Parallel Mapper"]
        FA["FeedbackAnalysisAgent"]
        FSA["FleetSupervisorAgent<br/>Supervisor"]
        PAC["PricingAgent<br/>@A2AClientAgent"]
        DA["DispositionAgent<br/>Local"]

        R --> FW
        FW --> FA
        FA --> FSA
        FSA --> PAC
        FSA --> DA
    end

    subgraph "Remote Pricing Service (localhost:8888)"
        AC["AgentCard"]
        AE["AgentExecutor"]
        PAI["PricingAgent<br/>AI Service"]

        AE --> PAI
    end

    PAC -->|"A2A Protocol"| AE

```

---

## Prerequisites

Before starting:

- **Completed [Step 07](../step-07/)** - This step directly builds on Step 7's architecture
- Application from Step 07 is stopped (Ctrl+C)
- Ports 8080 and 8888 are available (you'll run two applications simultaneously)
- Understanding of Step 7's dynamic model selection, Step 6's multimodal image analysis, Step 5's HITL Pattern, and Step 4's Supervisor Pattern (we keep the same patterns, just make PricingAgent remote)

Before starting:

- You have stopped (Ctrl+C) any running Quarkus instances
- You are in the root project directory (not a `step-XX` subdirectory)

---

## Understanding the Project Structure

The Step 08 code includes **two separate Quarkus applications**:

```
section-2/step-08/
├── multi-agent-system/          # Main car management application (port 8080)
│   ├── src/main/java/com/carmanagement/
│   │   ├── agentic/
│   │   │   ├── agents/
│   │   │   │   ├── PricingAgent.java              # A2A client agent
│   │   │   │   ├── DispositionAgent.java          # Local agent
│   │   │   │   ├── DispositionProposalAgent.java  # Creates proposals
│   │   │   │   ├── HumanApprovalAgent.java        # @HumanInTheLoop
│   │   │   │   └── FeedbackAnalysisAgent.java     # Parameterized feedback analyzer
│   │   │   └── workflow/
│   │   │       ├── FeedbackAnalysisWorkflow.java  # Parallel mapper analysis
│   │   │       └── CarProcessingWorkflow.java     # Main orchestrator
│   │   ├── model/
│   │   │   └── ApprovalProposal.java              # Approval entity
│   │   ├── resource/
│   │   │   └── ApprovalResource.java              # Approval REST endpoints
│   │   └── service/
│   │       └── ApprovalService.java               # Manages HITL workflow 
│   └── pom.xml
│
└── remote-a2a-agent/            # Remote pricing service (port 8888)
    ├── src/main/java/com/demo/
    │   ├── PricingAgentCard.java          # Describes agent capabilities
    │   ├── PricingAgentExecutor.java      # Handles A2A requests
    │   └── PricingAgent.java              # AI service for vehicle pricing
    └── pom.xml
```

**Why Two Applications?**

- Simulates a real-world scenario where different teams maintain different agents
- The pricing service could be reused by multiple client applications
- Demonstrates cross-application agent communication via A2A

---

> [!WARNING]
> **Warning: this chapter involves many steps**
> In order to build out the solution, you will need to go through quite a few steps.
> While it is entirely possible to make the code changes manually (or via copy/paste),
> we recommend starting fresh from Step 08 with the changes already applied.
> You will then be able to walk through this chapter and focus on the examples and suggested experiments at the end of this chapter.

#### Option 1: Continue from Step 07


If you want to continue building on top of Step-07 code, you'll need to restructure the directory and copy updated files:

#### Linux / macOS

```bash
cd section-2/step-07
mkdir -p multi-agent-system
mv mvnw mvnw.cmd pom.xml src multi-agent-system/
cp ../step-08/multi-agent-system/pom.xml ./multi-agent-system/pom.xml
mkdir -p remote-a2a-agent/src/main/java/com/demo
mkdir -p remote-a2a-agent/src/main/resources
cp ../step-08/remote-a2a-agent/mvnw ./remote-a2a-agent/
cp ../step-08/remote-a2a-agent/mvnw.cmd ./remote-a2a-agent/
cp ../step-08/remote-a2a-agent/pom.xml ./remote-a2a-agent/
cp ../step-08/remote-a2a-agent/src/main/resources/application.properties ./remote-a2a-agent/src/main/resources/
```

#### Windows

```cmd
cd section-2\step-07
mkdir multi-agent-system
move mvnw multi-agent-system\
move mvnw.cmd multi-agent-system\
move pom.xml multi-agent-system\
move src multi-agent-system\
copy ..\step-08\multi-agent-system\pom.xml .\multi-agent-system\pom.xml
mkdir remote-a2a-agent\src\main\java\com\demo
mkdir remote-a2a-agent\src\main\resources
copy ..\step-08\remote-a2a-agent\mvnw .\remote-a2a-agent\
copy ..\step-08\remote-a2a-agent\mvnw.cmd .\remote-a2a-agent\
copy ..\step-08\remote-a2a-agent\pom.xml .\remote-a2a-agent\
copy ..\step-08\remote-a2a-agent\src\main\resources\application.properties .\remote-a2a-agent\src\main\resources\
```

**Note:** The `remote-a2a-agent` directory now contains the necessary infrastructure (pom.xml, mvnw, application.properties, and shared models). The `com/demo` directory is empty and ready for you to create the A2A agent files in Part 2. You'll update `PricingAgent.java` in the `multi-agent-system` in Part 1 below.

#### Option 2: Follow along using the completed solution [Recommended]


If you prefer to follow along (without making any code changes), navigate to the completed `section-2/step-08/remote-a2a-agent` directory:

#### Linux / macOS

```bash
cd section-2/step-08/multi-agent-system
```

#### Windows

```cmd
cd section-2\step-08\multi-agent-system
```

---

## Part 1: Convert PricingAgent to A2A Client

The only change the main application needs in order to call the remote service is converting the `PricingAgent` from a local agent to an A2A client.

### Step 1: Update the PricingAgent to A2A Client

**This is the key change from Step 5!** The `PricingAgent` was a local agent with detailed pricing guidelines, depreciation tables, and an `@Output` post-processor. Now it becomes a simple client that delegates to the remote service.

**Step 5 Version (Local):**

- Had detailed `@SystemMessage` with pricing guidelines and depreciation tables
- Had `@Output` method to normalize value format
- Made decisions locally using AI

**Step 8 Version (A2A Client):**

- Uses `@A2AClientAgent` to connect to remote service
- Delegates all pricing logic to the remote service
- No `@Output` method needed — the remote service handles formatting

Update `multi-agent-system/src/main/java/com/carmanagement/agentic/agents/PricingAgent.java`:

**PricingAgent.java**
```java
{snippet:insert("section-2/step-08/multi-agent-system/src/main/java/com/carmanagement/agentic/agents/PricingAgent.java")}
```

**Let's break it down:**

#### `@A2AClientAgent` Annotation

```java
@A2AClientAgent(a2aServerUrl = "http://localhost:8888")
```

This annotation transforms the method into an **A2A client**:

- **`a2aServerUrl`**: The URL of the remote A2A server

#### The Method Signature

```java
String estimateValue(String carMake, String carModel, Integer carYear, String carCondition)
```

These parameters are sent to the remote agent as task inputs. The parameters match exactly what the remote PricingAgent expects (same as Step 5's local version).

#### How It Works

1. When this method is called, Quarkus LangChain4j:
    1. Creates an A2A Task with the method parameters as inputs
    2. Sends the task to the remote server via JSON-RPC
    3. Waits for the remote agent to complete the task
    4. Returns the result as a String

2. No manual HTTP requests needed
3. Type-safe: compile-time checking of parameters

---

## Part 2: Build the Remote A2A Server

Now let's build the remote pricing service that will handle A2A requests from the main application.

Navigate to the remote-a2a-agent directory:

```bash
cd remote-a2a-agent
```

### Step 2: Create the PricingAgent (AI Service)

The AI agent that estimates vehicle market values — the same logic that was local in Step 5.

In `src/main/java/com/demo`, create `PricingAgent.java`:

**PricingAgent.java**
```java
{snippet:insert("section-2/step-08/remote-a2a-agent/src/main/java/com/demo/PricingAgent.java")}
```

**Key Points:**

- **`@RegisterAiService`**: Registers this as an AI service
- **System message**: Identical to step-05's local PricingAgent — same pricing guidelines and depreciation tables
- **Parameters**: `carMake`, `carModel`, `carYear`, `carCondition` — exactly matching the client's method signature
- **No tools needed**: Pricing is purely LLM-based, no tool invocation

> [!NOTE]
> **AI Service vs. Agentic Agent**
> Notice this is a **traditional AI service** (from Section 1), not an agentic workflow. 
> The A2A server can expose both types.

### Step 3: Create the AgentCard

The **AgentCard** describes the agent's capabilities, skills, and interface.

In `src/main/java/com/demo`, create `PricingAgentCard.java`:

**PricingAgentCard.java**
```java
{snippet:insert("section-2/step-08/remote-a2a-agent/src/main/java/com/demo/PricingAgentCard.java")}
```

**Let's break it down:**

#### `@PublicAgentCard` Annotation

```java
@Produces
@PublicAgentCard
public AgentCard agentCard();
```

This makes the AgentCard available at the `/.well-known/agent-card.json` endpoint. 
Clients can query this endpoint to discover the agent's capabilities.

#### AgentCard Components

**Basic Information:**
```java
.name("Pricing Agent")
.description("Estimates the market value of a vehicle based on make, model, year, and condition.")
.url("http://localhost:8888/")
.version("1.0.0")
```

**Capabilities:**
```java
.capabilities(AgentCapabilities.builder()
        // streaming is off until the A2A Java SDK supports Quarkus 4
        .streaming(false)
        .pushNotifications(false)
        .build())
```

The card declares `streaming(false)` because the A2A Java SDK does not support Quarkus 4 yet, so leave streaming switched off or the pricing call will fail.

**Skills:**
```java
.skills(List.of(AgentSkill.builder()
    .id("pricing")
    .name("Vehicle pricing")
    .description("Estimates the market value of a vehicle based on make, model, year, and condition")
    .tags(List.of("pricing", "valuation"))
    .build()))
```

Skills describe what the agent can do. This helps clients discover appropriate agents for their needs.

**Transport Protocol:**
```java
.preferredTransport(TransportProtocol.JSONRPC.asString())
.supportedInterfaces(Collections.singletonList(
        new AgentInterface(TransportProtocol.JSONRPC.asString(), "http://localhost:8888/")))
```

Specifies that this agent communicates via JSON-RPC over HTTP.

### Step 4: Create the AgentExecutor

The **AgentExecutor** handles incoming A2A requests and orchestrates the AI agent.

In `src/main/java/com/demo`, create `PricingAgentExecutor.java`:

**PricingAgentExecutor.java**
```java
{snippet:insert("section-2/step-08/remote-a2a-agent/src/main/java/com/demo/PricingAgentExecutor.java")}
```

**Let's break it down:**

#### CDI Bean with AgentExecutor Factory

```java
@ApplicationScoped
public class PricingAgentExecutor \{
    @Produces
    public AgentExecutor agentExecutor(PricingAgent pricingAgent)
```

Produces an `AgentExecutor` bean that Quarkus LangChain4j will use to handle A2A task requests.

#### Task Processing

The executor extracts the input parameters from the incoming message and calls the PricingAgent:

```java
String agentResponse = pricingAgent.estimateValue(
        inputs[0],                      // carMake
        inputs[1],                      // carModel
        Integer.parseInt(inputs[2]),     // carYear
        inputs[3]);                     // carCondition
```

Extracts each parameter by index from the message parts. The order matches the client's method signature exactly.

#### Return the Result

```java
emitter.addArtifact(List.of(new TextPart(agentResponse)));
emitter.complete();
```

Creates a text part with the agent's response and sends it back to the client via the `AgentEmitter`. This completes the A2A task.

---

## Try It Out

You'll need to run **two applications simultaneously**.

### Terminal 1: Start the Remote A2A Server

#### Linux / macOS

```bash
cd remote-a2a-agent
./mvnw quarkus:dev
```

#### Windows

```cmd
cd remote-a2a-agent
mvnw quarkus:dev
```

Wait for:
```
Listening on: http://localhost:8888
```

The remote service is now running and ready to accept A2A requests for pricing!

### Terminal 2: Start the Main Application

Open a **new terminal** and run:

#### Linux / macOS

```bash
cd multi-agent-system
./mvnw quarkus:dev
```

#### Windows

```cmd
cd multi-agent-system
mvnw quarkus:dev
```

Wait for:
```
Listening on: http://localhost:8080
```

### Test the Complete Flow

Open your browser to [http://localhost:8080](http://localhost:8080).

You'll see the Fleet Status grid with inline feedback forms in the Action column and the approval notification button.

![Fleet Status Grid](../../images/agentic-UI-maintenance-returns-2.png)

Find the Honda Civic (status: Rented) in the Fleet Status grid and enter feedback indicating severe damage:

```
looks like this car hit a tree and is damaged beyond repair
```

Click **Return**.

**What happens?**

1. **Parallel Analysis** (`FeedbackAnalysisWorkflow`):
    1. `FeedbackTask.disposition()` executed by `FeedbackAnalysisAgent`: "Disposition required — severe damage"
    2. `FeedbackTask.maintenance()` executed by `FeedbackAnalysisAgent`: "Major repairs needed"
    3. `FeedbackTask.cleaning()` executed by `FeedbackAnalysisAgent`: "Not applicable"

2. **Supervisor Orchestration** (FleetSupervisorAgent):
    1. Analyzes feedback and determines disposition is required
    2. Invokes PricingAgent (remote via A2A) to estimate vehicle value
    3. Invokes DispositionAgent (local) to determine disposition

3. **A2A Communication** (for pricing):
    1. Client sends task to `http://localhost:8888`
    2. `AgentExecutor` receives and processes task
    3. `PricingAgent` (AI service) estimates the vehicle value
    4. Result flows back to client

4. **Local Disposition**:
    1. `DispositionAgent` determines action based on value and condition

5. **UI Update**:
    1. Car status → `DISPOSED`
    2. Car status updates to `PENDING_DISPOSITION` in the Fleet Status grid

### Check the Logs

**Terminal 1 (Remote A2A Server):**
```
Remote A2A PricingAgent called
```

**Terminal 2 (Main Application):**
```
[FeedbackAnalysisAgent/disposition] DISPOSITION_REQUIRED - Severe structural damage, uneconomical to repair
[FleetSupervisorAgent] Invoking PricingAgent for value estimation
[PricingAgent @A2AClientAgent] Sending task to http://localhost:8888
[PricingAgent @A2AClientAgent] Received result: Estimated Value: $12,500
[FleetSupervisorAgent] Invoking DispositionAgent
[DispositionAgent] Result: Car should be scrapped...
```

Notice the **cross-application communication** via A2A!

---

## Recovering When the Pricing Service Is Unavailable

Running the pricing logic in a separate application means that every car return needing a price now depends on a second process and on the network between the two. If the pricing team restarts its service while an employee is returning a damaged car, the call made by `PricingAgent` fails. Without any recovery this failure propagates to the caller and the whole return ends with an error, even though every other agent could have done its work.

An agentic system can declare an error handler to decide what happens in this situation. The handler is called when one of the agents fails, and it chooses between propagating the error, invoking the agent again, and supplying a result in its place so that the rest of the system carries on. In a distributed system a remote dependency that is temporarily unreachable is an expected condition, and deciding in a single place how the system degrades keeps a partial outage from stopping the work that does not depend on it.

If you are following the completed solution, the two code changes described below are already in place.

### Add an Error Handler to the Workflow

In LangChain4j the handler is a method annotated with `@ErrorHandler`. It receives an `ErrorContext` describing the failure and returns an `ErrorRecoveryResult` that tells the framework how to continue.

<mark>Open `multi-agent-system/src/main/java/com/carmanagement/agentic/workflow/CarProcessingWorkflow.java` and add the following method after the `@Output` method:</mark>

**CarProcessingWorkflow.java**
```java
{snippet:insert("section-2/step-08/multi-agent-system/src/main/java/com/carmanagement/agentic/workflow/CarProcessingWorkflow.java", "error-handler")}
```

<mark>Add the three imports it needs at the top of the file:</mark>

```java
import dev.langchain4j.agentic.agent.ErrorContext;
import dev.langchain4j.agentic.agent.ErrorRecoveryResult;
import dev.langchain4j.agentic.declarative.ErrorHandler;
```

The `ErrorContext` carries the name of the agent that failed, the `AgenticScope` and the exception. Here the name is that of the agentic method, so a failure of the A2A client `PricingAgent` is reported as `estimateValue`. The `ErrorRecoveryResult` returned by the handler selects one of three outcomes:

- `throwException()` propagates the error, which is also what happens when no handler is declared.
- `retry()` invokes the failed agent again, typically after the handler has corrected something in the scope.
- `result(value)` uses the given value as the result of the failed agent and lets the system carry on.

Invoking the pricing agent again would fail in the same way while the remote service is down, so for `estimateValue` the handler logs a warning and returns a result saying that the value is unknown. The handler also recovers from one more expected condition: when the workflow finishes without ever asking a human, the `approvalDecision` that `CarConditionFeedbackAgent` reads is missing from the scope, so the handler writes an empty value and retries the agent, which then falls back to the supervisor decision. The failure of any other agent is still propagated.

An error handler declared on the root agent of the system receives the failures of every agent nested below it. This is why the method sits on `CarProcessingWorkflow` and not on `FleetSupervisorAgent`, even though the supervisor is the one that actually invokes the pricing agent.

### Send Cars Without a Price to Human Approval

The fallback keeps the workflow running, but the supervisor still has to decide what to do with a car whose value it does not know. Its instructions compare the estimated value with the approval threshold to choose between the two disposition paths from [Step 05](../step-05/), and an unknown value is neither above nor below that threshold. Disposing of a car without knowing what it is worth is a decision a person should confirm, so the first step of the supervisor's `dispositionMessage` tells the model to treat an unavailable price as a high value, which sends the car through `DispositionProposalAgent` and `HumanApprovalAgent`.

**FleetSupervisorAgent.java**
```java hl_lines="7"
{snippet:insert("section-2/step-08/multi-agent-system/src/main/java/com/carmanagement/agentic/agents/FleetSupervisorAgent.java:52", "74")}
```

Like the rest of the supervisor's prompt, this line is an instruction to the model and not a condition evaluated in Java, so the exercise below checks in the log and in the UI that the supervisor followed it.

### Stop the Remote Agent and Return a Car

The main application does not contact the remote agent when it starts. It fetches the agent card the first time the pricing agent is invoked, so it starts normally even when the pricing service is down, and an outage only shows when a car needs a price. With the remote server stopped the connection is refused and the call fails immediately. A server that accepts the connection without ever returning its card makes that first invocation fail after 30 seconds by default, a limit that the `resolutionTimeoutSeconds` attribute of `@A2AClientAgent` changes.

<mark>In Terminal 1, stop the remote A2A server with `Ctrl+C`.</mark> Leave the main application running in Terminal 2.

The return to try is the low-value scenario of [Step 05](../step-05/), in which the Ford Focus was expected to go straight to `DispositionAgent` without asking for approval.

<mark>In the Fleet Status grid, find the Ford Focus (status: Rented), enter the following feedback and click **Return**:</mark>

```
The car is totaled, completely inoperable, very old
```

When the supervisor asks for the value of the car, the pricing call fails and the main application logs two warnings in Terminal 2. One is written by the `AgentLoggingListener` added in Step 05, which reports the failed agent with the message of the exception, and the other by the error handler. The excerpt below is illustrative and shows only the message part of each line, where the text after `failed:` depends on the underlying error:

```
Agent estimateValue failed: <exception message>
Pricing agent unavailable, continuing with a fallback value
```

The return itself does not fail. The supervisor receives `Estimated Value: unknown (pricing service unavailable)` where it expected an estimate, and its instructions tell it to treat the car as high-value. Since the listener also logs every agent that starts after the failure, the same log shows whether the supervisor went on to the proposal and approval agents.

<mark>Wait for the **Approval Needed** button to appear in the UI and click it to open the approval request.</mark> The value on the card is what the reviewer has to go on, so check that it reflects the missing estimate. <mark>Choose **Keep & Repair** or **Dispose** to let the workflow complete.</mark>

The experiments at the end of this page need the pricing service again. <mark>Start the remote server again in Terminal 1 with the same command as before.</mark> To check that pricing is back, return another rented car with feedback that requires disposition and look for `Remote A2A PricingAgent called` in Terminal 1.

---

## How It All Works Together

Let's trace the complete flow:

```mermaid
sequenceDiagram
    participant User
    participant Service as CarManagementService
    participant Workflow as CarProcessingWorkflow
    participant FeedbackWF as FeedbackAnalysisWorkflow
    participant Supervisor as FleetSupervisorAgent
    participant PricingClient as PricingAgent<br/>@A2AClientAgent
    participant A2A as A2A Protocol<br/>(JSON-RPC)
    participant Executor as AgentExecutor
    participant PricingRemote as PricingAgent<br/>AI Service
    participant Disposition as DispositionAgent<br/>(Local)

    User->>Service: Return car with severe damage
    Service->>Workflow: processCarReturn(...)

    rect rgb(255, 243, 205)
    Note over Workflow,FeedbackWF: Parallel Analysis
    Workflow->>FeedbackWF: Execute
    par Concurrent Execution
        FeedbackWF->>FeedbackWF: FeedbackAnalysisAgent<br/>with FeedbackTask.cleaning()
    and
        FeedbackWF->>FeedbackWF: FeedbackAnalysisAgent<br/>with FeedbackTask.maintenance()
    and
        FeedbackWF->>FeedbackWF: FeedbackAnalysisAgent<br/>with FeedbackTask.disposition()<br/>Result: "DISPOSITION_REQUIRED"
    end
    end

    rect rgb(212, 237, 218)
    Note over PricingClient,PricingRemote: A2A Communication (Pricing)
    Supervisor->>PricingClient: Estimate vehicle value
    PricingClient->>A2A: Create Task with inputs
    A2A->>Executor: POST /tasks
    Executor->>PricingRemote: estimateValue(...)
    PricingRemote->>Executor: Return valuation
    Executor->>A2A: Update task status
    A2A->>PricingClient: Return result
    end

    rect rgb(248, 215, 218)
    Note over Supervisor,Disposition: Local Disposition
    Supervisor->>Disposition: processDisposition(...)
    Disposition->>Supervisor: Return recommendation
    end

    Supervisor->>Workflow: Return disposition result
    Workflow->>Service: Return CarConditions
    Service->>Service: Set status to DISPOSED
    Service->>User: Update UI
```

---

## Understanding the A2A Implementation

### Client Side (`@A2AClientAgent`)

The A2A client agent is remarkably simple:

```java
@A2AClientAgent(a2aServerUrl = "http://localhost:8888", ...)
String estimateValue(...)      // PricingAgent
```

Quarkus LangChain4j handles:

- Creating the A2A task
- Serializing method parameters as task inputs
- Sending the HTTP request via JSON-RPC
- Waiting for the response
- Deserializing the result

### Server Side (AgentCard + AgentExecutor)

The server requires more components:

| Component | Purpose |
|-----------|---------|
| **AgentCard** | Describes agent capabilities, published at `/.well-known/agent-card.json` endpoint |
| **AgentExecutor** | Receives and processes A2A task requests |
| **AgentEmitter** | Updates task status and sends results back to client |
| **AI Agent** | The actual AI service (PricingAgent) |

This separation allows:
- Agents to focus on business logic
- A2A infrastructure to handle protocol details
- **Remote agents to be reused** — any application can connect to the pricing service via A2A

> [!NOTE]
> **Disabling A2A Authorization**
> Starting from A2A SDK version 1.3.1, authorization is **required by default** on A2A servers. Since this workshop does not configure any authentication mechanism (e.g., API keys or OAuth), the remote agent's `application.properties` includes:
>
> ```properties
> a2a.authorization.required=false
> ```
>
> This explicitly disables the authorization check so the server accepts unauthenticated requests. In a production environment, you would configure proper authorization instead of disabling it.

---

## Key Takeaways

- **A2A enables distributed agents**: Different teams can maintain specialized agents in separate systems
- **`@A2AClientAgent` is powerful**: Simple annotation transforms a method into an A2A client
- **AgentCard describes capabilities**: Clients can discover what remote agents can do
- **AgentExecutor handles protocol**: Separates A2A infrastructure from agent logic
- **Tasks vs. Messages**: A2A supports both task-based and conversational interactions
- **Type-safe integration**: Method parameters automatically become task inputs
- **Remote agents integrate seamlessly**: Works with existing workflows and local agents
- **Two runtimes communicate**: Real-world simulation of distributed agent systems
- **Selective distribution**: Not every agent needs to be remote — only distribute what benefits from it (e.g., the pricing service can be reused by other applications)
- **Local + remote mix**: Combining local agents (DispositionAgent) with remote A2A agents (PricingAgent) in the same workflow
- An `@ErrorHandler` on the root workflow turns the failure of a remote agent into a fallback result, so an outage of the pricing service sends the car to human approval instead of failing the return

---

## Experiment Further

### 1. Add Agent Discovery

The AgentCard is published at `http://localhost:8888/.well-known/agent-card.json`. Try:

```bash
curl http://localhost:8888/.well-known/agent-card.json | jq
```

You'll see the full agent description including the pricing skill, capabilities, and transport protocols.

### 2. Test Different Disposition Scenarios

Try these feedback examples:

**Scenario 1: Sell the car**
```
Minor engine issues, good body condition, low mileage. Repair cost: $800.
```

**Scenario 2: Donate the car**
```
Old car, high mileage, runs but needs work. Market value low.
```

**Scenario 3: Scrap the car**
```
Total loss from flood damage, electrical system destroyed.
```

Observe how the remote agent makes different decisions!

### 3. Create Your Own A2A Agent

What other specialized agents could be useful?

- **Route Planner Agent**: Plans maintenance schedules for the fleet
- **Insurance Agent**: Assesses insurance claims for damaged cars
- **Inventory Agent**: Tracks fleet availability across locations

Try creating a simple A2A server for one of these!

### 4. Monitor A2A Communication

Add logging to see the JSON-RPC messages:

```properties
# In application.properties
quarkus.log.category."io.a2a".level=DEBUG
```

This shows the raw A2A protocol messages.

---

## Troubleshooting

<details class="warning">
<summary>Connection refused to localhost:8888</summary>

Make sure the remote A2A server is running in Terminal 1. Check for:
```
Listening on: http://localhost:8888
```

If you see "Port already in use", another application is using port 8888. You can change it in `remote-a2a-agent/src/main/resources/application.properties`:
```properties
quarkus.http.port=8889
```

Then update the client's `a2aServerUrl` accordingly.

</details>


<details class="warning">
<summary>Task execution timeout</summary>

If the remote agent takes too long to respond, you might see a timeout error. The default timeout is sufficient for most cases, but you can increase it if needed by configuring the A2A client.

</details>


<details class="warning">
<summary>Parameter mismatch errors</summary>

If you see errors about missing parameters, verify that:

- Client agent method parameter names match what AgentExecutor extracts
- The text parts are extracted in the correct order in the `AgentExecutor`
- All required parameters are being sent by the client

</details>


<details class="warning">
<summary>Both applications on same port</summary>

If you see "Port already in use" on 8080:

- Make sure you stopped the application from Step 07
- Only run the main application from `multi-agent-system`, not from a previous step directory
- Check for zombie Java processes: `ps aux | grep java`

</details>


---
## Cleanup

Before moving to the conclusion, let's clean up:

1. **Stop both running servers**:
    - In Terminal 1 (remote-a2a-agent): Press `Ctrl+C`
    - In Terminal 2 (multi-agent-system): Press `Ctrl+C`

---


## What's Next?

You've successfully distributed the pricing service as a remote A2A agent while keeping the rest of the system local!

You learned how to:

- Convert local agents to remote A2A services
- Connect to remote agents using `@A2AClientAgent`
- Build A2A servers with AgentCard and AgentExecutor
- Integrate remote agents into complex workflows
- Run multiple Quarkus applications that communicate via A2A
- Understand the architectural trade-offs between local and distributed agents

**Key Progression:**
- **Step 4**: Sophisticated local orchestration with Supervisor Pattern
- **Step 5**: Human-in-the-Loop for safe, controlled autonomous decisions
- **Step 6**: Multimodal image analysis for enriched feedback
- **Step 7**: Dynamic model selection for cost-effective, risk-aware decisions
- **Step 8**: Distributed architecture with A2A protocol

Congratulations on completing the final step of Section 2! Ready to wrap up? Head to the conclusion to review everything you've learned and see how these patterns apply to real-world scenarios!

[Continue to Conclusion - Mastering Agentic Systems](../conclusion/)

---

## Additional Resources

- [A2A Protocol Specification](https://a2a.dev)
- [Quarkus LangChain4j Documentation](https://docs.quarkiverse.io/quarkus-langchain4j/dev/)
- [Quarkus LangChain4j Agentic Module](https://docs.quarkiverse.io/quarkus-langchain4j/dev/agentic.html)
