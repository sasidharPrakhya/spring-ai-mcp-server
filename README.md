# spring-ai-mcp-server

An [MCP](https://modelcontextprotocol.io) server built with **Spring AI 2.1**. It lets AI clients such as Claude Code answer questions like *"orders-db is down, who is affected?"* from a service catalogue.

The catalogue is made-up sample data in `services.json`.

## What clients get

| Kind | Name | Use |
|---|---|---|
| Tool | `search_services` | Find services by words from their name, team or description |
| Tool | `get_service` | One service: team, tier, dependencies and runbook |
| Tool | `outage_impact` | Everything affected by an outage, also through other services |
| Resource | `runbook://{name}` | What to do when a service is down |
| Prompt | `triage` | Start handling an outage |

## Run it

You need Java 21. No API key is needed, because the client brings the model.

```
export CATALOGUE_TOKEN=$(openssl rand -hex 24)
./mvnw spring-boot:run
```

Connect Claude Code from a terminal with the same `CATALOGUE_TOKEN`:

```
claude mcp add --transport http service-catalogue http://localhost:8081/mcp \
  --header "Authorization: Bearer $CATALOGUE_TOKEN"
```

Then ask: *"orders-db is down. Who should I tell first?"*

## Worth a look

- **Locked by default.** Spring AI's MCP endpoint is open to anyone who can reach it. `AccessFilter` asks for a token and rejects browser pages from other sites, which could otherwise call a server on localhost. The app does not start without a token.
- **Work the model should not do itself.** `outage_impact` follows the dependency chain in Java, so the answer is exact.
- **Errors that help.** An unknown name returns the list of known names, so the model can correct itself. Case does not matter, so `Orders-DB` works too.
- **Honest hints.** Every tool is marked read-only, which clients can use when they decide what to ask you about.
- **Separate layers.** `ServiceCatalogue` knows nothing about MCP. `CatalogueMcp` only describes it to clients.

## Tests

`./mvnw test` starts the server and talks to it over HTTP with a real MCP client: tools, resource, prompt, errors and rejected requests.

## Limits

- One shared token suits a demo or a small team. For separate users, put OAuth in front of it.
- The app only listens on `127.0.0.1`. Use HTTPS before you open it to a network.

## Licence

MIT
