---
title: "Mastering Agentic Systems"
layout: page
content-toc: true
---
# Conclusion: Mastering Agentic Systems

Congratulations! You've completed **Section 2: Agentic Systems** of the Quarkus LangChain4j workshop.

Over the past eight steps — plus an optional bonus deployment step — you've journeyed from simple AI agents to sophisticated distributed multi-agent systems with human oversight, multimodal capabilities, and adaptive model selection.
Let's reflect on what you've built and why these patterns matter.

---

## Your Journey Through Agentic Systems

### Step 01: Introduction to AI Agents

You started by transforming a traditional AI service into an **autonomous agent** that could use tools.

**What you built:**
- `CleaningAgent`: An agent that analyzes feedback and decides which car wash services to request
- `CleaningTool`: A tool that the agent calls to execute car wash actions

**Key concepts:**
- **Agent autonomy**: The LLM decides when and how to use tools based on context, but you decide whether you control the flow or let an AI manage it
- **Tool calling**: Declarative `@Tool` annotations make methods available to agents
- **Separation of concerns**: Agents focus on reasoning; tools handle actions

**Why it matters:** This pattern is fundamental to building AI systems that can take action in the real world. 
Instead of just answering questions, agents can interact with systems, databases, and APIs to accomplish tasks.

---

### Step 02: Composing Agent Workflows

You learned how to orchestrate multiple agents working together through **workflows**.

**What you built:**
- `CarConditionFeedbackAgent`: Analyzes feedback to determine car condition
- `CarProcessingWorkflow`: A sequence workflow coordinating car wash and condition analysis
- Understanding of **AgenticScope's state**: The shared context enabling agent collaboration

**Key concepts:**
- **Workflow composition**: Building complex systems from simple agent building blocks
- **Sequence workflows**: Agents execute in order, each building on previous results
- **AgenticScope's state**: A shared key-value store for passing data between agents
- **@Output methods**: Extract and combine results from multiple agents

**Why it matters:** Real-world problems rarely fit into a single agent's capabilities. 
Workflows let you compose specialized agents, each excellent at one task, into systems that solve complex multi-step problems.

---

### Step 03: Building Nested Workflows

You mastered the art of **composing workflows within workflows**, unlocking truly sophisticated agent architectures.

**What you built:**
- `FeedbackWorkflow`: Parallel analysis by two agents running concurrently
- `CarAssignmentDecisionAgent`, a decision agent that asks the decision model configured in `application.properties` which team handles the car next and returns a `CarAssignment` value
- `CarAssignmentWorkflow`: Conditional routing based on what actions are needed
- `CarProcessingWorkflow`: Three-level nested workflow orchestrating everything
- Agents for maintenance, cleaning, and comprehensive feedback analysis

**Key concepts:**
- **Parallel workflows**: Concurrent agent execution for improved response time
- **Conditional workflows**: Dynamic routing based on runtime conditions
- A **decision agent** returns a typed answer from a decision model instead of generated text, and the conditional workflow routes the car on that answer
- **Activation conditions**: Boolean logic controlling when agents execute
- **Nested composition**: Workflows containing other workflows, up to any depth
- **Priority routing**: Handling critical issues before routine tasks

**Why it matters:** Production AI systems need to handle complex, branching logic. Nested workflows with parallel and conditional execution give you the control to build efficient, sophisticated systems while maintaining clarity and type safety.

---

### Step 04: Supervisor Pattern for Dynamic Orchestration

You learned how to build **autonomous, context-aware orchestration** using supervisor agents.

**What you built:**
- `FleetSupervisorAgent`: AI-driven supervisor using `@SupervisorAgent` annotation
- `FeedbackAnalysisAgent`: A unified feedback analyzer driven by `FeedbackTask` configurations
- `FeedbackAnalysisWorkflow`: A parallel mapper workflow that runs the same agent for cleaning, maintenance, and disposition analysis
- `PricingAgent`: Vehicle valuation specialist
- Adaptive workflow that adjusts based on business conditions

**Key concepts:**
- **Supervisor pattern**: AI agents that orchestrate other agents
- **Autonomous orchestration**: Supervisor decides which agents to invoke
- **Parameterized parallel analysis**: One feedback agent runs multiple times with different task definitions
- **`@ParallelMapperAgent`**: A workflow pattern for invoking the same agent in parallel across a list of items
- **`@Output` transformation**: Parallel workflow results are reshaped into a structured record for downstream agents
- **Context-aware routing**: Decisions based on multiple factors (demand, condition, value)
- **Flexible business logic**: Adjust behavior via prompts, not code changes

**Why it matters:** Real-world systems need to adapt to changing conditions. Supervisor agents provide intelligent, context-aware orchestration that can handle complex scenarios without hardcoded logic. This makes systems more flexible and easier to maintain.

---

### Step 05: Human-in-the-Loop Pattern

You learned how to add **human oversight** to autonomous systems, ensuring critical decisions receive human approval before execution.

**What you built:**
- `DispositionProposalAgent`: Creates disposition proposals for human review
- `HumanApprovalAgent`, which pauses the workflow until a human approves or rejects the proposal in the UI, and reaches the `ApprovalService` through a `@CdiBean` parameter
- An enhanced `FleetSupervisorAgent` that routes high-value vehicles through the approval workflow, now a bean class that injects the approval threshold from the configuration
- Value-based routing: Different paths for high-value vs. low-value vehicles
- Approval tracking: Status and reasoning stored for audit trails
- `AgentLoggingListener`, a CDI bean that logs when each agent starts, completes or fails

**Key concepts:**
- **Human-in-the-Loop (HITL)**: AI proposes, humans decide, system executes only if approved
- **Two-phase workflow**: Proposal generation → Human review → Conditional execution
- **Value-based routing**: Different workflows based on business thresholds
- **Fallback paths**: Alternative actions when proposals are rejected
- **Audit trails**: Complete tracking of approval decisions and reasoning
- An agent that needs an injected value can be a **CDI bean class** with a `native` agentic method, while the other agents stay interfaces
- A **`@CdiBean` parameter** gives a `static` method of an agent interface access to a CDI bean
- An **`AgentListener` bean** is registered on all the agents of the application and is notified when one of them starts, completes or fails

**Why it matters:** Not all decisions should be fully autonomous. High-stakes decisions (financial, safety, legal) often require human judgment. HITL provides a safety net while still leveraging AI for analysis and recommendations. It builds trust, ensures compliance, and maintains accountability while automating routine decisions.

---

### Step 06: Multimodal Agents

You added **multimodal capabilities** to the car return workflow, enabling the system to process both text and images.

**What you built:**
- `CarImageAnalysisAgent`: Analyzes car images and enriches rental feedback with visual observations
- Multipart form upload: Image upload in the rental return form
- `ImageContent` integration: Converting uploaded files to LangChain4j's multimodal format
- Enrichment pattern: New agent output replaces an existing scope variable for seamless downstream integration

**Key concepts:**
- **Multimodal agents**: Processing text and images together in a single LLM call
- **`ImageContent`**: LangChain4j's representation of image data for multimodal models
- **`@UserMessage` on `ImageContent`**: Automatically includes images in the message to the LLM
- **Enrichment pattern**: Using `outputKey` to augment existing workflow data without changing downstream agents
- **Graceful degradation**: Agent handles missing images by returning feedback unchanged

**Why it matters:** Real-world data is multimodal. Text descriptions are often incomplete or subjective. By combining visual analysis with textual feedback, AI systems can make more informed decisions. The enrichment pattern demonstrates how to add new capabilities to existing workflows with minimal disruption.

---

### Step 07: Dynamic Model Selection

You implemented **dynamic model selection** so the system automatically uses a more capable LLM for high-value vehicle decisions while keeping costs down for routine cases.

**What you built:**

- `DispositionProposalAgent` as a bean class that injects a base and an advanced model and chooses between them based on the vehicle's estimated value
- Named model configuration: Two models (`gpt-5.4-mini` and `gpt-5.4`) configured side-by-side in `application.properties`
- `@ChatModelSupplier` on `DispositionProposalAgent`: Dynamic per-invocation model selection using runtime data

**Key concepts:**

- **Named models**: Configuring multiple LLM backends in a single application with `quarkus.langchain4j.openai.<modelName>.*`
- **`@ModelName`**: Qualifier for injecting a specific named model into a CDI bean
- A **`@ChatModelSupplier`** method provides the `ChatModel` of an agent, as an instance method in an agent class and a `static` one in an agent interface
- An agent declared as a **bean class** injects the models itself. An injected `ChatModel` field never selects the model of the agent by itself, since this is what the supplier's return value does
- The **parameters of the supplier** are resolved from the AgenticScope, so the supplier, invoked at each invocation of the agent, can receive the outputs of earlier agents and select the model from them

**Why it matters:** Not all decisions carry equal risk. A scrapped $50,000 car is far more costly than a $3,000 one. Dynamic model selection lets you balance cost against quality — using a cheaper model for routine decisions and a stronger model when the stakes justify it. The selection rule sits in a single method of the agent class, so it can change without touching the agent's prompts.

---

### Bonus Step: Deploying to Kubernetes

If you completed the bonus step, you took the entire system built in steps 01–08 and deployed it to a real Kubernetes cluster.

**What you did:**
- Packaged both Quarkus applications as container images using `quarkus:image-push`
- Deployed PostgreSQL, the remote A2A agent, and the main multi-agent system to a `miles-and-smiles` namespace
- Used Quarkus `%prod` profile properties to switch from localhost URLs to Kubernetes service names automatically
- Exposed the application externally via an OpenShift Route (or Gateway API HTTPRoute on vanilla Kubernetes)

**Key concepts:**
- **JBang deployment scripts**: A portable, self-contained alternative to shell scripts for complex deployment workflows
- **Quarkus profiles in production**: `%prod.` property prefixes make dev/prod configuration switches seamless and explicit
- **Kubernetes service discovery**: Applications communicate via DNS service names rather than hardcoded IPs
- **Health probes**: Liveness, readiness, and startup probes ensure the deployment sequence waits for each component before proceeding

**Why it matters:** Building an agentic system is one thing — shipping it is another. Kubernetes gives your agents reliable service discovery, health monitoring, and scalability. The profile-based configuration pattern means your local development experience stays fast and simple while the production deployment is fully automated.

---

### Step 08: Distributed Agents with A2A

You extended beyond single-application boundaries to build **distributed multi-agent systems** using the A2A protocol.

**What you built:**
- `PricingAgent` (client): Connects to remote agents via `@A2AClientAgent`
- Remote A2A server: Complete pricing service running independently
- `AgentCard`: Describes remote agent capabilities
- `AgentExecutor`: Handles A2A protocol communication
- Two Quarkus applications communicating across HTTP
- An `@ErrorHandler` on the root `CarProcessingWorkflow` that returns a fallback value when the pricing agent fails, together with a line in the supervisor prompt that treats a car of unknown value as high-value, so that it goes through human approval

**Key concepts:**
- **A2A protocol**: Open standard for agent-to-agent communication
- **Distributed architecture**: Agents running in separate systems
- **Tasks vs. Messages**: Different interaction patterns for different needs
- **Agent discovery**: AgentCard enables clients to find and understand remote agents
- **Protocol abstraction**: Declarative annotations hide complex protocol details
- **Error recovery** with an `@ErrorHandler` method lets a workflow replace the output of a failed agent with a fallback value, or rethrow the failure

**Why it matters:** Enterprise systems are inherently distributed. Different teams, departments, or organizations may develop specialized agents. A2A lets you integrate these agents seamlessly, creating ecosystems where agents from different sources collaborate to solve problems.

---

## The Rationale: Why Agentic Systems?

### Control Over Autonomy

The agentic approach gives you **precise control over agent autonomy**:

- **Agents** have autonomy within their domain (choosing which tools to use, reasoning about inputs)
- **Workflows** control the structure (when agents run, in what order, under what conditions)
- **You** maintain the overall architecture and business logic

This is fundamentally different from fully autonomous agent frameworks where you describe a goal and hope the agent figures it out. 
With Quarkus LangChain4j's agentic module, you get:

- Predictable execution paths
- Clear debugging and testing
- Type safety throughout
- Explicit control flow

You learned about the **supervisor pattern** in Step 04, which is a powerful way to control autonomy by having a higher-level agent oversee and coordinate lower-level agents.
The supervisor plans tasks and monitors execution, making dynamic decisions about which agents to invoke.
The supervisor controls the flow of other agents, but the agents themselves remain autonomous within their tasks.

### Composability and Reusability

The workflow patterns you learned enable:

- **Specialization**: Each agent does one thing well
- **Composition**: Complex behaviors emerge from simple building blocks
- **Reusability**: Agents and workflows can be used in multiple contexts
- **Maintainability**: Changes to one agent don't cascade through the system

### Production-Ready Architecture

The patterns you've learned are production-ready:

- **Type safety**: Compile-time checking catches errors before runtime
- **Declarative APIs**: Annotations make intent clear and reduce boilerplate
- **Observability**: Clear workflow structure makes logging and monitoring straightforward
- **Testing**: Individual agents and workflows can be tested in isolation
- **Scalability**: Distributed architectures support growing workloads

---

## Key Design Patterns

Throughout this section, you've learned several fundamental patterns:

### Pattern 1: Agent + Tool

**Structure:**
```
Agent (reasoning) → Tool (action)
```

**When to use:** Single autonomous decision-making with side effects

**Example:** `CleaningAgent` + `CleaningTool`

---

### Pattern 2: Sequence Workflow

**Structure:**
```
Agent A → Agent B → Agent C
```

**When to use:** Multi-step processes where each step builds on previous results

**Example:** `CleaningAgent` → `CarConditionFeedbackAgent`

---

### Pattern 3: Parallel Workflow

**Structure:**
```
      ┌─ Agent A ─┐
Input ├─ Agent B ─┤ → Combined Output
      └─ Agent C ─┘
```

**When to use:** Independent analyses that can run concurrently

**Example:** `FeedbackAnalysisWorkflow` running `FeedbackAnalysisAgent` in parallel with cleaning, maintenance, and disposition task configurations

---

### Pattern 4: Conditional Workflow

**Structure:**
```
Input → Condition Check → Agent A (if condition met)
                       └→ Agent B (if different condition)
                       └→ Skip (if no conditions met)
```

**When to use:** Dynamic routing based on runtime state

**Example:** `CarAssignmentWorkflow` routing to maintenance, car wash, or disposition

---

### Pattern 5: Nested Workflow

**Structure:**
```
Main Workflow
├─ Sub-Workflow 1 (Parallel)
│  ├─ Agent A
│  └─ Agent B
├─ Sub-Workflow 2 (Conditional)
│  ├─ Agent C
│  └─ Agent D
└─ Agent E
```

**When to use:** Complex systems requiring multiple coordination strategies

**Example:** `CarProcessingWorkflow` orchestrating everything

---

### Pattern 6: Multimodal Enrichment

**Structure:**
```
Input (text + image) → Analysis Agent → Enriched text output
```

**When to use:** Adding visual or other non-text data to improve decision quality

**Example:** `CarImageAnalysisAgent` analyzing car photos to enrich rental feedback

---

### Pattern 7: Distributed Agent (A2A)

**Structure:**
```
Local Agent (client) → A2A Protocol → Remote Agent (server)
```

**When to use:** Cross-system integration, team independence, specialized services

**Example:** `PricingAgent` calling a remote pricing service

---

### Pattern 8: Human-in-the-Loop (HITL)

**Structure:**
```
Agent Analysis → Proposal Creation → Human Review → Conditional Execution
                                                   └→ Fallback (if rejected)
```

**When to use:** High-stakes decisions, compliance requirements, trust-building, edge cases

**Example:** `DispositionProposalAgent` → `HumanApprovalAgent` → Execute if approved

---

## From AI Services to Agentic Systems

Remember Section 1, where you built traditional AI services? Here's how agentic systems differ:

| Aspect | AI Services (Section 1) | Agentic Systems (Section 2) |
|--------|------------------------|----------------------------|
| **Autonomy** | None (deterministic method calls) | Agents choose when to use tools |
| **Composition** | Manual orchestration in code | Declarative workflows |
| **Structure** | Flat service calls | Nested, composable workflows |
| **Distribution** | Single application | Multi-application with A2A |
| **Control Flow** | Imperative (procedural code) | Declarative (annotations) |
| **Use Case** | Simple Q&A, classification | Complex multi-step automation |

**When to use each:**

- **AI Services**: Simple tasks, straightforward LLM interactions, single-step operations
- **Agentic Systems**: Complex workflows, tool orchestration, multi-agent collaboration, distributed systems

---

## Real-World Applications

The patterns you've learned apply to countless real-world scenarios:

### Customer Support Automation
```
Ticket Analysis Agent →
  ├─ FAQ Agent (if simple question)
  ├─ Documentation Search Agent (if technical)
  └─ Escalation Agent (if complex)
```

### Data Processing Pipeline
```
Parallel Analysis:
  ├─ Data Quality Agent
  ├─ Schema Validation Agent
  └─ Anomaly Detection Agent
→ Conditional Action:
  ├─ Auto-Fix Agent (if minor issues)
  ├─ Alert Agent (if major issues)
  └─ Approve Agent (if clean)
```

### E-commerce Order Processing
```
Order Receipt →
  ├─ Inventory Check Agent
  ├─ Payment Processing Agent (A2A to payment service)
  ├─ Fraud Detection Agent
  └─ Shipping Coordination Agent
```

### DevOps Automation
```
Incident Detection →
  ├─ Log Analysis Agent
  ├─ Metric Analysis Agent
  └─ Root Cause Agent
→ Conditional Response:
  ├─ Auto-Remediation Agent (if known issue)
  ├─ Rollback Agent (if deployment related)
  └─ Alert Agent (if unknown)
```

---

## Best Practices You've Learned

### 1. Design for Clarity
- Make workflows explicit and visible
- Use descriptive agent and output names
- Document activation conditions

### 2. Embrace Specialization
- Each agent should have a focused purpose
- Avoid "god agents" that try to do everything
- Compose specialized agents into powerful workflows

### 3. Control Autonomy Carefully
- Use workflows to define structure
- Let agents be autonomous within their domain
- Don't over-constrain with too many conditions

### 4. Think in Layers
- Simple agents at the bottom
- Workflows for coordination
- Nested workflows for complex orchestration

### 5. Plan for Distribution
- Design agents with clear interfaces
- Use descriptive outputs that other agents can understand
- Consider which agents might benefit from being remote

### 6. Test at Every Level
- Test individual agents in isolation
- Test workflows with mock agents
- Test integration points carefully

---

## Final Thoughts

Agentic systems represent a fundamental shift in how we build AI-powered applications:

- **From prompts to workflows**: Moving beyond single LLM calls to orchestrated agent systems
- **From monoliths to composition**: Building complex behaviors from simple, reusable agents
- **From single applications to ecosystems**: Agents collaborating across system boundaries

The `quarkus-langchain4j-agentic` module gives you the tools to build these systems with the reliability, type safety, and developer experience you expect from Quarkus.

You've mastered:
- Agent autonomy and tool calling
- Workflow composition (sequence, parallel, conditional)
- AgenticScope's state for agent collaboration
- Nested workflow architectures
- Multimodal image analysis with the enrichment pattern
- Distributed systems with A2A protocol
- Human-in-the-Loop pattern for safe, controlled decision-making

You're now equipped to build production-ready agentic systems that solve real-world problems.

In addition, Quarkus Langchain4J also provides seamless integration with the broader Quarkus ecosystem, allowing you to leverage a wide range of extensions and tools to enhance your AI applications further.
It also adds security features, monitoring, and scalability options that are essential for enterprise-grade AI applications.

**Welcome to the future of AI application development!**

If you enjoyed this workshop, star the repository on GitHub so other developers can find it: [github.com/quarkusio/quarkus-workshop-langchain4j](https://github.com/quarkusio/quarkus-workshop-langchain4j).
