<div align="center">

# TeamFlow · backend

The API, the MCP server and the live changes of [TeamFlow](https://github.com/MacheroKiller/mephisto-hub/tree/main/apps/teamflow).

[![Deploy](https://github.com/MacheroKiller/teamflow-backend/actions/workflows/deploy.yml/badge.svg)](https://github.com/MacheroKiller/teamflow-backend/actions/workflows/deploy.yml)
![Java 21](https://img.shields.io/badge/Java-21-E76F00?logo=openjdk&logoColor=white)
![Spring Boot 4.1](https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?logo=springboot&logoColor=white)
![Spring AI](https://img.shields.io/badge/Spring_AI-MCP-6DB33F?logo=spring&logoColor=white)
![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)
![Testcontainers](https://img.shields.io/badge/tests-Testcontainers-2496ED?logo=docker&logoColor=white)

[**API reference**](https://teamflow.amuryllis.com/api/docs) · [OpenAPI](https://teamflow.amuryllis.com/api/v1/openapi) · [What TeamFlow is, and why it is built this way](https://github.com/MacheroKiller/mephisto-hub/tree/main/apps/teamflow)

</div>

## API

Everything is under `/api/v1`, and the web uses the same endpoints as your scripts. They are all in the [reference](https://teamflow.amuryllis.com/api/docs), where you can also try them. Only the stream of live changes is just for the web.

```bash
curl "https://teamflow.amuryllis.com/api/v1/stories?assignee=me" \
  -H "Authorization: Bearer $TEAMFLOW_TOKEN"
```

- **Lists** arrive in pages: `{ "items": […], "page": 1, "size": 20, "totalItems": 1, "totalPages": 1 }`.
- **Errors** share one shape, and a rejected form also says which `fields` are wrong:

  ```json
  { "status": 401, "code": "unauthorized", "message": "The token is missing, wrong, expired or revoked" }
  ```

- **Editing a story** sends the `version` that you read. If somebody changed it in between, the answer is a 409.
- **Too many requests** get a 429 with `Retry-After`. A token has 120 per minute.

## Tokens

They are created in the web, in **API tokens**, and last from 1 to 365 days. The whole token is shown once: the database only keeps its hash.

| | Program | AI assistant | Web session |
| --- | :---: | :---: | :---: |
| Read, with permission to read | ✅ | ✅ | ✅ |
| Create stories, with permission to write | ✅ | as proposals | ✅ |
| Edit and move stories, with permission to write | ✅ | ✅ | ✅ |
| Create and rename projects, with permission to write | ✅ | — | ✅ |
| Accept, discard or undo proposals | — | — | ✅ |
| Sprints, members, tokens, password and email | — | — | ✅ |

## MCP

`POST /api/mcp`, over HTTP and without sessions, so a restart goes unnoticed. Only the token of an AI assistant gets in. How to connect one is [in the README of the app](https://github.com/MacheroKiller/mephisto-hub/tree/main/apps/teamflow#connect-claude).

| Tool | What for |
| --- | --- |
| `list_projects` | Projects, with their sprints and members |
| `list_stories` | Search, or see the board, the backlog or a sprint |
| `get_story` | One story, with its version |
| `sprint_report` | What is done and what is pending |
| `create_stories` | Propose from 1 to 20 at once |
| `update_story` | Title, description and who takes it |
| `move_story` | Another column, a sprint or the backlog |

A token that only reads does not even see the last three.

## Run it

You need Java 21 and Docker.

```bash
docker compose up -d                                # PostgreSQL, on port 5433
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run   # http://localhost:8080
```

The `dev` profile sends no real emails. To see them, start this before, in another terminal. It shows each code and keeps each email in `target/mail`:

```bash
java src/test/java/com/amuryllis/teamflow_backend/support/Mailbox.java
```

The tests bring their own PostgreSQL with Testcontainers, so they only need Docker running:

```bash
./mvnw test
```

### Settings

| Variable | |
| --- | --- |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | The database |
| `JWT_SECRET` | Signs the sessions. Outside `dev` the app does not start without it |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | Any SMTP server. Without them the app starts, and offers no recovery by email |
| `MAIL_CODE_KEY` | Protects the codes of the emails, with 32 characters or more |

Limits and quotas are in [`application.properties`](src/main/resources/application.properties). To change the password of an account without a confirmed email, on the server:

```bash
docker exec -it teamflow-backend java -jar app.jar reset-password USERNAME
```

## License

[MIT](LICENSE) © 2026 Amin Esteban Barbosa Vargas
