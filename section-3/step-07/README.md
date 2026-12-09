# Step 07: Persistent trip approval

This step is Step 06 plus PostgreSQL persistence. The agent pipeline, `@McpClientAgent` destination intelligence, pricing tool, output guardrails, Flow descriptor, REST envelopes, and browser UI are inherited from Step 06.

`quarkus-flow-jpa` stores workflow checkpoints and supplies Hibernate ORM with Panache transitively. `quarkus-jdbc-postgresql` supplies the database driver.

## Run

Use Java 21 or newer, Docker or Podman, and a real `OPENAI_API_KEY`. Start the companion MCP server (`../step-04-mcp-server`) on port 8085 first. Keep this step's `.envrc` setting, `TESTCONTAINERS_REUSE_ENABLE=true`, enabled so the PostgreSQL Dev Services container survives application restarts.

```bash
./mvnw quarkus:dev
```

Open http://localhost:8080 and http://localhost:8080/q/dev. Never run `clean` while dev mode is running.

The dev profile uses schema `update` and Flow auto-restore is enabled. Restart with the same database and unchanged workflow definition to resume persisted approval waits. As in Step 06, the Langfuse and OpenTelemetry tracing extensions from Step 05 are omitted here so dev mode and container reuse only manage PostgreSQL and Kafka.

## Tests

```bash
./mvnw test -Dquarkus.http.test-port=0
```

The default Surefire suite runs only Step 07 persistence tests (`PersistentTripPlanStoreTest` and `TripPlanStoreLifecycleTest`) against an isolated PostgreSQL Dev Services container with container reuse disabled. Tests need no real API key, live model, or running MCP server.

## Restart probe

`FlowRestartProbe` is opt-in and excluded from the default Surefire suite. Each command below starts and stops a separate Quarkus test JVM against a disposable PostgreSQL container:

```bash
docker run --rm -d --name step07-restart-probe -p 127.0.0.1:55434:5432 -e POSTGRES_DB=restart -e POSTGRES_USER=restart -e POSTGRES_PASSWORD=restart postgres:18
export TRIP_RESTART_JDBC_URL=jdbc:postgresql://localhost:55434/restart
./mvnw test -Dtest=FlowRestartProbe -Dtrip.restart.phase=prepare -Dquarkus.http.test-port=0
./mvnw test -Dtest=FlowRestartProbe -Dtrip.restart.phase=restore -Dquarkus.http.test-port=0
./mvnw test -Dtest=FlowRestartProbe -Dtrip.restart.phase=verify -Dquarkus.http.test-port=0
docker stop step07-restart-probe
```

## Guides

- [Quarkus Flow](https://quarkiverse.github.io/quarkiverse-docs/quarkus-flow/dev/index.html)
- [Hibernate ORM with Panache](https://quarkus.io/guides/hibernate-orm-panache)
- [Transactions](https://quarkus.io/guides/transaction)
- [Datasources and Dev Services](https://quarkus.io/guides/datasource)
