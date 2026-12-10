# AGENTS.md

This file provides guidance to agents when working with code in this repository.

## Project Overview

This repository contains a comprehensive, hands-on workshop for building AI-infused applications and agentic systems using Quarkus and LangChain4j. The workshop teaches developers how to integrate Large Language Models into Quarkus applications, build intelligent chatbots with structured outputs and guardrails, implement Retrieval-Augmented Generation (RAG) patterns, use remote tools via Model Context Protocol (MCP), design agentic systems with workflow and supervisor patterns, and build enterprise-grade trip planning systems with advanced orchestration patterns.

The workshop follows the Miles of Smiles car rental company across three sections that together tell a complete customer journey: Section 1 builds a customer-facing support chatbot (before the trip), Section 2 handles fleet operations behind the scenes (after the trip), and Section 3 delivers an intelligent trip planning experience (planning the trip).

## Technology Stack

The workshop uses Java 21 with the latest stable Quarkus release and the corresponding LangChain4j Quarkiverse extension. Versions are kept current and should not be hardcoded in documentation or agent instructions — check the individual step `pom.xml` files for the actual versions in use. Maven handles the build process, and the documentation site is generated with Quarkus Roq from `docs/` using Maven only, with no Python dependency. The site uses the quarkus.io theme, `io.quarkus:quarkus-website-theme`, a snapshot published from `https://quarkus.io/maven/`; its header, footer, colours and grid live in that jar, and `docs/web/main.scss` adds the workshop layout on top. The UI components leverage Vaadin Web Components and wc-chatbot for the chat interface.

## Project Structure

This is a multi-module Maven project organized into three sections. The first section contains 10 steps focused on AI-infused applications, covering topics from basic LLM integration and AI Services through prompt engineering, structured outputs, guardrails, RAG patterns, MCP integration, and observability. These steps are located in `section-1/step-XX/` directories, with the final state available in `section-1/step-10/`. Step 08 also has a companion application, `section-1/step-08-mcp-server`, which stays on Quarkus 3 until the MCP server extension supports Quarkus 4.

The second section contains 9 steps dedicated to agentic systems, exploring agentic workflows, multi-agent collaboration, supervisor patterns, and Agent-to-Agent (A2A) communication. Steps 01–07 are single Maven modules located in `section-2/step-XX/` directories. Step 08 and the bonus Step 09 each hold two modules, `multi-agent-system` and `remote-a2a-agent`. Step 09 is a Kubernetes/OpenShift deployment step (`section-2/step-09/`) whose JBang script deploys the Section 2 multi-agent system and remote A2A agent to a cluster with a single command.

The third section contains 7 steps (plus a step-00 baseline and intro crash course) dedicated to enterprise agentic AI patterns, built around the Customer Trip Planner narrative. Topics include agent skills and dynamic discovery, guardrails and compliance, voting and loop patterns with adaptive model selection, MCP integration with deterministic `@McpClientAgent` invocation, AI-powered testing, evaluation, and observability, and persistent state with event-driven workflows (Quarkus Flow + Kafka + PostgreSQL). A2A communication is covered by Section 2 Step 08, not Section 3. Each step is a single Maven module in `section-3/step-XX/` (steps `00`–`07`), with a standalone companion MCP server in `section-3/step-04-mcp-server` used from Step 04 onward.

When editing Section 3, read `section-3/README.md`. Each step builds on the previous one. Change only what that lesson introduces, propagate fixes forward through later steps, and keep each step's Maven tests scoped to that lesson (do not duplicate earlier test suites into later steps).

The Section 3 frontend is the exception to the per-step rule. `app.js` and `index.html` under `src/main/resources/META-INF/resources/` must stay byte-identical in all eight steps (`step-00` through `step-07`), so participants never have to touch frontend files. Apply any frontend change to every step, backward as well as forward, and keep it working with both the bare-plan API of Steps 00–05 and the workflow status API from Step 06 on.

Test scoping rule: a step's default `./mvnw test` covers only what that step adds. When a new step is created by copying a previous snapshot, its earlier test suites must not be carried over; earlier coverage stays in its originating step's CI job. Only add or adapt tests for the current lesson.

The documentation lives in the `docs/` directory and can be served locally at http://localhost:8080/ or accessed online at https://quarkus.io/quarkus-workshop-langchain4j/.

## Building and Running

You'll need Java 21 or higher and Maven 3.8 or higher. You'll also need an OpenAI API key or access to a compatible LLM endpoint.

Each step is a self-contained Quarkus application. To run any step, navigate to its directory and execute `./mvnw quarkus:dev`. The application will start on http://localhost:8080 with Quarkus dev mode features like live reload and the dev UI enabled.

To build the entire project from the root directory, run `./mvnw clean install`. This builds all modules in sequence.

For the documentation, run the docs build from inside the `docs` directory: `cd docs && ../mvnw quarkus:dev` (Docker must be running for the Kroki diagram container). The documentation will be available at http://localhost:8080/. Run `cd docs && ../mvnw test` to check that the site still generates correctly. Do not run these as `./mvnw -f docs <goal>` from the repository root: the forked test JVM locates the Maven workspace from the working directory, resolves the root aggregator pom, and fails with `Failed to determine the Maven artifact` because the aggregator does not include the docs module. See `docs/README.md` for the full contribution guide.

## Development Conventions

AI Services are defined as interfaces annotated with `@RegisterAiService`. These services are typically `@SessionScoped` to maintain conversation continuity across multiple interactions.

In Sections 2 and 3, agents are defined as interfaces where each method carries the `@Agent` annotation alongside `@UserMessage` (and optionally `@SystemMessage`) to define behavior and prompts. Section 2 also declares a few agents as CDI bean classes, as described under Key Architectural Patterns. Tools are classes with methods annotated with `@Tool` and are registered via `@ToolBox`.

The package structure differs between sections. Section 1 uses the simpler `dev.langchain4j.quarkus.workshop` package. Section 2 uses `com.carmanagement` with subpackages for `agentic`, `model`, `resource`, and `service`. Section 3 uses `com.tripplanner` with the same subpackage layout (`agentic`, `model`, `resource`, `service`).

LLM configuration is handled in `application.properties`, and each step may have specific configuration requirements. API keys should be set via environment variables or properties files.

## Workshop Workflow

Each step builds incrementally on the previous one, and the step directories contain the final state of that step. Participants can start from any step by copying or opening that directory directly. When working with the workshop, make changes in a working copy rather than directly in the step directories.

The workshop is designed for progressive learning, with earlier steps being simpler and later steps introducing more advanced concepts. When helping with workshop content, always check the corresponding documentation in `docs/content/section-X/step-XX.md` for context and instructions.

## Key Architectural Patterns

The AI Service pattern is straightforward:

```java
@SessionScoped
@RegisterAiService
public interface CustomerSupportAgent {
    String chat(String userMessage);
}
```

The Agent pattern used in Sections 2 and 3 is more elaborate. `@Agent` goes on the interface method and carries a `description` and an `outputKey` (the key under which the result is stored in the `AgenticScope`). `@Skills` can be added to enable dynamic skill injection at runtime:

```java
public interface MyAgent {

    @UserMessage("Do something with {input}")
    @Agent(description = "Agent description", outputKey = "result")
    @Skills
    MyResult doSomething(String input);
}
```

In Section 2, an agent becomes a CDI bean class in the step where one of its helper methods first needs an injected bean or configuration value. The agentic method is then `public native`, the helpers (`@SupervisorRequest`, `@ChatModelSupplier`, ...) are instance methods instead of `static` ones, and the class carries no scope annotation because `@ApplicationScoped` is the default:

```java
public class MyAgent {

    @ConfigProperty(name = "my.threshold")
    int threshold;

    @SupervisorAgent(outputKey = "result", subAgents = { OtherAgent.class })
    public native String supervise(String input);

    @SupervisorRequest
    String request(String input) {
        return "Handle " + input + " with threshold " + threshold;
    }
}
```

Every other agent stays an interface with `static` helpers. `@A2AClientAgent` and `@HumanInTheLoop` agents stay interfaces too: with the extension version in use their class form fails, the first at runtime and the second at build time, so a `static` method takes a `@CdiBean` parameter when it needs a bean.

Tools follow a simple pattern:

```java
@Tool("Tool description")
public String toolMethod(String param) {
    // Implementation
}
```

## Important Considerations

Each step directory is a complete, runnable project. Don't assume dependencies between steps. The root `pom.xml` is just a parent aggregator, and each step has its own complete `pom.xml` with all necessary dependencies.

LLM endpoints, API keys, and model configurations vary by step, so always check `application.properties` in the specific step you're working with. The workshop uses web components for the chat interface, with UI code typically located in `src/main/resources/META-INF/resources/`.

Section 1 uses a simpler package structure and focuses on single-agent patterns, while Section 2 introduces more complex package organization and multi-agent systems. Section 3 builds on both with enterprise-grade patterns (skills, persistent state, Quarkus Flow, voting/loop orchestration, PlannerAgent, MCP, A2A, and LLM evaluation). Steps 8 and beyond in Section 1, as well as steps in Sections 2 and 3, may involve external services or remote agents, so check for additional setup requirements.

## Documentation Writing Guidelines

A detailed style guide for workshop documentation is maintained at `.agents/skills/workshop-docs-style/SKILL.md`. Read it before writing or editing any file under `docs/content/`. The key points are summarised here. `docs/README.md` covers the site itself: layouts, styles and the theme rules that need care.

Write natural, flowing prose rather than the AI pattern of bullet points followed by colon-separated descriptions. The reference voice is Section 1 of the workshop, which was written by the project owner.

Avoid the em-dash clarification pattern (`X — it does Y`). Write it as a full sentence instead. Avoid `**Label**: description` inline patterns, and avoid "Key Points:" / "Key Takeaways:" bullet blocks after code snippets.

Avoid creating artificial section divisions like "Part 1" or "Step 1" within a single page. The page table of contents provides navigation structure. Use descriptive headings.

Use `<mark>highlighted text</mark>` action directives whenever the reader is expected to do something: open a file, run a command, click a button. Roq's Markdown engine does not support the old MkDocs `==...==` delimiter.

Use bullet lists only when they genuinely aid readability: form field values, prerequisites, troubleshooting checks, or sequential commands. For everything else, prefer paragraphs.

## Common Commands

Start a step in dev mode with `./mvnw quarkus:dev`. Build without tests using `./mvnw clean package -DskipTests`. Run tests with `./mvnw test`. Clean build artifacts with `./mvnw clean`.

For documentation, build with `cd docs && ../mvnw clean package`, test with `cd docs && ../mvnw test`, or serve with live reload using `cd docs && ../mvnw quarkus:dev`. Always run these from inside `docs`: the `-f docs` form from the root breaks the test bootstrap, which cannot find the docs project in the root aggregator's workspace.

## Workshop Resources

The workshop website is available at https://quarkus.io/quarkus-workshop-langchain4j/. Additional resources include the Quarkus LangChain4j Guide at https://docs.quarkiverse.io/quarkus-langchain4j/, the LangChain4j Documentation at https://docs.langchain4j.dev/, and the Quarkus Documentation at https://quarkus.io/guides/.
