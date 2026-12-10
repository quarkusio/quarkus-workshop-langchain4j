# Step 01: Agent skills

The Miles of Smiles trip planner uses Quarkus LangChain4j agents to recommend a vehicle, create an itinerary, and estimate costs. Markdown skills supply vehicle and trip-specific guidance through `activate_skill`. The supplied page renders the plan from `POST /trip/plan`; no extra endpoint or UI component is needed to inspect rest days and driving descriptions.

Compared with Step 00, this step adds the skills dependency, Markdown guidance, agent skill annotations and activation instructions, and skills configuration. Vehicle selection and itinerary planning still run in parallel before cost estimation. The workflow, four-field `TripPlan` response, and UI are unchanged. Step 02 keeps this baseline and adds guardrails, guarded rental pricing, and safe error display.

Follow the [workshop chapter](../../docs/content/section-3/step-01.md) for setup and the seven-day family-trip exercise. Run `./mvnw quarkus:dev` with the configured model credentials available to the process.

## Skills and dev mode

Skill content is loaded into memory when the application starts, so editing a `SKILL.md` file has no effect until the application restarts. The chapter's exercise edits the family skill while dev mode is running, so this step watches that file:

```properties
%dev.quarkus.live-reload.watched-resources=skills/family-trip/SKILL.md
```

With this setting, an edit to the family skill triggers a live reload on the next request, and the following plan reflects the new content. Additional skill files can be added as a comma-separated list.

## Test

Step 01 adds skills only; it has no automated tests. Run `./mvnw test` to confirm the build (Surefire is configured with `failIfNoTests=false`). Contract and workflow checks stay in Step 00; guardrail tests start in Step 02. Validate skill activation through the dev UI and the family-trip exercise in the workshop chapter.

## Guides

- [Quarkus LangChain4j skills](https://docs.quarkiverse.io/quarkus-langchain4j/dev/skills.html)
- [Quarkus LangChain4j Dev UI](https://docs.quarkiverse.io/quarkus-langchain4j/dev/dev-ui.html)
- [Quarkus dev mode](https://quarkus.io/guides/dev-mode-differences)
