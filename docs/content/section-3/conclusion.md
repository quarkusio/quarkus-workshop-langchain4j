---
title: "Enterprise Agentic Patterns"
layout: page
content-toc: true
---
# Conclusion: Enterprise Agentic Patterns

You've completed Section 3. Over seven steps (plus the Step 00 baseline), you built a Customer Trip Planner that started as a synchronous multi-agent pipeline and grew into a grounded, evaluated, persistent, event-driven system.

## What you built

The trip planner began in Step 00 with parallel vehicle and itinerary research agents, a cost estimator, and a synchronous REST endpoint. Each subsequent step added one enterprise concern without rewriting what came before.

Step 01 introduced agent skills as Markdown files on the classpath, giving the agents domain-specific guidance that can be updated without changing code. Step 02 added output guardrails and a rental pricing tool with input guardrails, so the planner catches unsuitable recommendations and invalid tool arguments before they reach the customer.

Step 03 brought in voting and iterative loops. Three evaluators score the same vehicle recommendation, a voting strategy averages their scores, and a reviser keeps improving the vehicle until it passes. If it still falls short after three revisions, the planner gives up with a `quality_not_met` error. Nobody wants to send a mediocre car on a family holiday. This step also introduced adaptive model selection, which switches the reviser to a more capable model once the recommendation is close to passing.

Step 04 connected the planner to external services through MCP. Dedicated `@McpClientAgent` interfaces call the weather and points-of-interest tools deterministically before the research agents run, without giving the language model the option to skip them. Step 05 added an evaluation harness that runs invariant checks and a judge model against saved trip samples, producing a score and explanation on the OpenTelemetry trace in Langfuse so you can compare runs after a prompt or model change.

Step 06 moved the verified planner into an event-driven workflow using Quarkus Flow and Kafka. The workflow generates a plan, pauses for the customer's approval without holding an HTTP connection open, and resumes when a decision event arrives. Step 07 made that workflow durable by persisting Flow checkpoints and trip state in PostgreSQL, so an application restart does not lose a customer's pending trip.

## Patterns worth keeping

A few patterns from this section transfer directly to other systems.

Skills as external content let domain experts change agent behavior without a code change or redeployment. Output guardrails separate enforcement from generation, so the model can produce freely while a deterministic check or judge model catches what it shouldn't return. The voting and loop pattern applies anywhere a single model call isn't reliable enough: run narrow evaluators in parallel, aggregate their verdicts, and revise within an explicit limit.

MCP integration with `@McpClientAgent` gives you remote tool execution without the unpredictability of letting the model decide whether to call the tool at all. Running evaluation as a test suite lets you catch regressions every time you change a prompt or swap a model, combining deterministic invariants with a judge model for subjective quality. Quarkus Flow with persistence turns that agent pipeline into a long-running workflow that can pause for human decisions and survive restarts.

## Where to go from here

Section 2 Step 08 covers A2A communication if you want to distribute agents across services. The Quarkus LangChain4j documentation at [docs.quarkiverse.io](https://docs.quarkiverse.io/quarkus-langchain4j/) has the full API reference for everything used in this section. The [LangChain4j docs](https://docs.langchain4j.dev/) cover the underlying Java library.

If you're deploying to production, the bonus step in Section 2 walks through Kubernetes deployment with Quarkus profiles, health probes, and service discovery. Add the observability setup from Step 05 and you get traces and evaluation scores from production runs too. Management has already asked for a dashboard.

If you enjoyed this workshop, star the repository on GitHub so other developers can find it: [github.com/quarkusio/quarkus-workshop-langchain4j](https://github.com/quarkusio/quarkus-workshop-langchain4j).
