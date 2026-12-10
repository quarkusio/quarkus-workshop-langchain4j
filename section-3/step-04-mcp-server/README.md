# Step 04 companion: Trip Intelligence MCP server

This standalone Quarkus application exposes the weather forecast (`getWeatherForecast`) and points-of-interest (`getPointsOfInterest`) MCP tools over Streamable HTTP at `http://localhost:8085/mcp`. Steps 04 through 07 of Section 3 connect to this server.

Points of interest are stored in PostgreSQL (provisioned automatically by Dev Services) and seeded from `src/main/resources/import.sql` at startup. Weather responses come from deterministic workshop fixtures (`sunny` by default, or `-Dquarkus.profile=severe-weather`, `empty-poi`, `malformed-response`, or `timeout`).

## Run

Start Docker or Podman for PostgreSQL Dev Services, then run:

```bash
./mvnw quarkus:dev
```

## Tests

```bash
./mvnw test
```

## Guides

- [Quarkus MCP Server](https://docs.quarkiverse.io/quarkus-mcp-server/dev/index.html)
- [Hibernate ORM with Panache](https://quarkus.io/guides/hibernate-orm-panache)
