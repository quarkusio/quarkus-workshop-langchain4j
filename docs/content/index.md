---
title: "Building Agentic AI Systems with Java"
layout: home
description: "Hands-on workshop for building AI-infused applications and agentic systems using Quarkus and LangChain4j"
image: logo.png
---
# Building Agentic AI Systems with Java: Quarkus LangChain4j Workshop

Welcome to the Building Agentic AI Systems with Java: Quarkus LangChain4j Workshop!
This workshop will guide you through building **AI-infused applications** and **agentic systems** using Quarkus and LangChain4j.

You will learn how to:

- Integrate LLMs (Language Models) into your Quarkus application
- Build a chatbot using Quarkus
- Configure and send prompts to the LLM
- Implement guardrails for safe interactions
- Build simple and advanced RAG (Retrieval-Augmented Generation) patterns
- Use remote tools via the Model Context Protocol (MCP)
- Connect with remote agents using Agent-to-Agent (A2A) communication
- Design agentic systems using workflow and supervisor patterns

---

## Workshop Scenario

The workshop follows Miles of Smiles, a fictional car rental company, across three sections that together tell a complete customer journey.

The workshop is divided into three sections:

- **Section 1 – AI-infused application (10 steps):**
  You'll progressively build a customer-facing support chatbot, starting with basic LLM integration and adding features such as structured outputs, guardrails, RAG, MCP integration, and observability.

- **Section 2 – Agentic systems (8 steps + bonus):**
  You'll build a new multi-agent architecture, introducing agentic workflows, supervisor patterns, human-in-the-loop, multimodal agents, and Agent-to-Agent (A2A) communication, with a bonus step that covers deploying to Kubernetes/OpenShift.

- **Section 3 – Enterprise agentic AI patterns (7 steps + baseline):**
  You'll build an intelligent trip planning system using enterprise agent patterns, including agent skills, guardrails, voting and loop orchestration, adaptive model selection, MCP integration with `@McpClientAgent`, LLM-based evaluation and tracing with Langfuse, and resilient event-driven workflows with Quarkus Flow, Kafka, and PostgreSQL.

Each step builds on the previous one, with the results stored in separate directories (`step-XX`):

- Final solution for Section 1: `section-1/step-10`
- Final solution for Section 2: `section-2/step-08`
- Final solution for Section 3: `section-3/step-07`

---

## How to Work with Steps

> [!TIP]
> We recommend starting with the `main` branch, then opening the project from `step-01` in your IDE.  
> If you prefer, you can make a copy of the directory instead.

> [!NOTE]
> To reset to a particular step, either overwrite your working directory with the content of that step,  
> or open the project directly from the desired step directory.

---

![Quarkus LangChain4j Workshop Architecture](images/global-architecture.png)

---

## Let's Get Started

First, check the [requirements](requirements/) page to prepare your environment.

Once ready, you can pick one of these entries points to start the workshop:

- If you discover Quarkus and Quarkus LangChain4j, start with [Section 1 - AI Apps](section-1/step-01/).
- If you want to learn more advanced AI-Infused features, such as MCP, Guardrails, Observability, and Fault Tolerance, start with [Section 1 - Step 08](section-1/step-08/).
- If you want to jump directly into agentic systems, start with [Section 2 - Agentic Workflows](section-2/step-01/).
- If you want to jump straight into enterprise agentic patterns (skills, guardrails, voting loops, MCP, evaluation, and Quarkus Flow), start with [Section 3 - Enterprise Patterns](section-3/step-00/).
