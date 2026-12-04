---
title: "Requirements"
layout: page
content-toc: true
---
# Requirements

## Software Requirements

- **JDK 21.0 or later** – [Download from Adoptium](https://adoptium.net/)
- **OpenAI API key** – provided by the workshop organizer, or another OpenAI-compatible provider (see [Using another model provider](#using-another-model-provider))
- **Podman or Docker** – see [Podman installation](https://podman.io/getting-started/installation) or [Docker installation](https://docs.docker.com/get-docker/)
    - If you use Podman, we recommend [Podman Desktop](https://podman-desktop.io/docs/installation) for easier container management.
- **IDE with Java support** – IntelliJ, Eclipse, VSCode (with Java extension), etc.
- **Terminal** – to run commands
- _(Optional)_ **Git** – [Installation guide](https://git-scm.com/book/en/v2/Getting-Started-Installing-Git)

[//]: # (???+ note "Want to use our environment rather than yours?")

[//]: # (    If you are running this as part of an instructor-led workshop and have been provided a virtual machine, [click here]&#40;rhel-setup.md&#41; to learn about how to use it if you'd prefer it over using your own laptop.)


---

## AI Model Requirements

You will need an OpenAI API key to complete this workshop.  
If your instructor provided a key, use that one. Otherwise, [create an API key](https://developers.openai.com/api/docs/quickstart).

<details class="info">
<summary>No instructor-provided key?</summary>

New OpenAI developer accounts receive $5 in free trial credits.  
If you already used your credits, you’ll need to fund your account.

> [!TIP]
> Don’t worry — this workshop is inexpensive. The total cost should not exceed **$0.50 (~€0.43)**.  
> See the [OpenAI pricing calculator](https://openai.com/api/pricing/).

</details>


Once you have a key, set it as an environment variable:

#### Linux / macOS

```bash
export OPENAI_API_KEY=<your-key>
```

#### Windows PowerShell

```powershell
$Env:OPENAI_API_KEY = <your-key>
```

### Using another model provider

The steps use the OpenAI extension, but they are not tied to OpenAI's own service. Many providers offer an OpenAI-compatible API, and so do local runtimes such as [Ollama](https://ollama.com/). Each step reads the endpoint from the `OPENAI_BASE_URL` environment variable and the model name from `OPENAI_MODEL`. When these variables are not set, the step calls OpenAI with the model it was written for.

<mark>To use Ollama, for example, pull a model and set the variables in the terminal where you start the step:</mark>

#### Linux / macOS

```bash
export OPENAI_BASE_URL=http://localhost:11434/v1/
export OPENAI_MODEL=llama3.2:3b
export OPENAI_API_KEY=ollama
```

#### Windows PowerShell

```powershell
$Env:OPENAI_BASE_URL = "http://localhost:11434/v1/"
$Env:OPENAI_MODEL = "llama3.2:3b"
$Env:OPENAI_API_KEY = "ollama"
```

Ollama ignores the API key, but the steps still read `OPENAI_API_KEY` at startup, so any value works.

Some later steps configure additional named models, such as `advancedModel` in Section 2 and `enhancedModel` and `judgeModel` in Section 3. They use `OPENAI_BASE_URL` as well, but they keep the model names written in their `application.properties`. Your provider needs to serve a model under that name, or you can override it with the matching environment variable, for example `QUARKUS_LANGCHAIN4J_OPENAI_ADVANCEDMODEL_CHAT_MODEL_MODEL_NAME`. The decision agent in Section 2 Step 03 calls OpenAI's Decisions API, which other providers may not offer.

The prompts, tools and structured outputs in the workshop were written for OpenAI models. Smaller local models can give noticeably different answers and may not handle tool calls reliably.

If your provider has its own API instead, Quarkus LangChain4j offers dedicated extensions, for example for [Ollama](https://docs.quarkiverse.io/quarkus-langchain4j/dev/ollama-chat-model.html), [Google Gemini](https://docs.quarkiverse.io/quarkus-langchain4j/dev/gemini-chat-model.html), [Anthropic](https://docs.quarkiverse.io/quarkus-langchain4j/dev/anthropic-chat-model.html), [Mistral AI](https://docs.quarkiverse.io/quarkus-langchain4j/dev/mistral-chat-model.html) and [IBM watsonx.ai](https://docs.quarkiverse.io/quarkus-langchain4j/dev/watsonx-chat-model.html). Using one of them means replacing `quarkus-langchain4j-openai` in the step's `pom.xml` and the `quarkus.langchain4j.openai.*` properties in `application.properties`. The [models overview](https://docs.quarkiverse.io/quarkus-langchain4j/dev/models.html) lists every supported provider.

---

## Good to Know

### Quarkus Dev Mode

Run your Quarkus app in **dev mode** from the project directory:

```bash
./mvnw quarkus:dev
```

Dev mode automatically recompiles your code on every change.
Your app will be available at http://localhost:8080/.

> [!WARNING]
> **Switching steps**
> Stop the running application (Ctrl+C) before starting the next step.

### Dev UI

Quarkus ships with a [Dev UI](https://quarkus.io/guides/dev-ui), available only in dev mode at [http://localhost:8080/q/dev/](http://localhost:8080/q/dev/).
Think of it as your **toolbox** when building Quarkus applications.

### Debugging

To debug an app in dev mode, put breakpoints in your code and attach your IDE debugger.
In IntelliJ, use `Run > Attach to Process` and select the Quarkus process.
Other IDEs (Eclipse, VSCode) support similar remote debugging.

---

## Getting the Workshop Material

Either clone the repository with Git or download a ZIP archive.

### With Git

```shell
git clone https://github.com/quarkusio/quarkus-workshop-langchain4j.git
cd quarkus-workshop-langchain4j
```

### Direct Download

```shell
curl -L -o workshop.zip https://github.com/quarkusio/quarkus-workshop-langchain4j/archive/refs/heads/main.zip
unzip workshop.zip
cd quarkus-workshop-langchain4j-main
```

---

## Pre-Warming Caches

This workshop requires downloading Maven dependencies and Docker images.
To avoid bandwidth issues during the session, we recommend pre-downloading them.

### Warm up Maven

```shell
./mvnw verify
```

> [!TIP]
> This command not only downloads dependencies but also verifies your setup before the workshop.

### Warm up Docker Images

* Podman: `podman pull pgvector/pgvector:pg17`
* Docker: `docker pull pgvector/pgvector:pg17`

---

## Importing the Project in Your IDE

> [!TIP]
> Open the project from `section-1/step-01` in your IDE and use that directory throughout the workshop.

If you get stuck, simply switch to the `step-xx` directory of the last completed step.

---

## Next Step

Once ready, you can pick one of these entries points to start the workshop:

- If you discover Quarkus and Quarkus LangChain4j, start with [Section 1 - AI Apps](../section-1/step-01/).
- If you want to learn more advanced AI-Infused features, such as MCP, Guardrails, Observability, and Fault Tolerance, start with [Section 1 - Step 08](../section-1/step-08/).
- If you want to jump directly into agentic systems, start with [Section 2 - Agentic Workflows](../section-2/step-01/).
