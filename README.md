# Year 4 Teacher Assistant

A chat-based planning assistant for Jen, a Year 4 teacher at a UK primary
school. She plans topics, learning objectives and lessons in one
conversation with Claude, and a viewer pane beside the chat shows the
results: topic and lesson documents, and the week's timetable. It runs on a
home server and is reached only over Tailscale.

Start with the docs. They are the source of truth for what the app should
do and why:

| File | What it holds |
|---|---|
| `docs/product-spec.md` | What the app does and for whom (concept and scope) |
| `docs/technical-spec.md` | Architecture, data model, tool surface, deployment |
| `docs/decisions-log.md` | Dated decisions and their reasons; append one whenever a real decision is made |
| `docs/prototype-checklist.md` | What's built, and the current phase plan |
| `docs/feature-backlog.md` | Post-v1 features and Jen's usage feedback |

## Layout

```
backend/    Spring Boot (Java 21) + Postgres, the Claude agent loop and its tools
            Flyway migrations: backend/src/main/resources/db/migration
client/     React + Vite PWA: chat pane and viewer pane
backup/     Nightly pg_dump script, run by the compose `backup` service
docs/       Specs, decisions log, checklist, sample schemes of work
```

## Running it (home server)

1. Copy `.env.example` to `.env` and set `ANTHROPIC_API_KEY` and
   `DB_PASSWORD`. `.env` is gitignored; never commit it.
2. Start everything:

   ```sh
   docker compose up -d --build
   ```

   This runs three containers:
   - `app` serves the client and the API on port 8080. One image: the
     Dockerfile builds the React client and Spring Boot serves it.
   - `postgres` is not published to the host.
   - `backup` writes a compressed dump to `./backups` every night at 02:00
     (Europe/London) and keeps 14 days.
3. Open `http://<server's tailscale name>:8080` on the iPad.

The database schema is owned by Flyway. Migrations run automatically when
the app starts, and Hibernate only validates that the entities match. To
change the schema, add a new `V<n>__description.sql` file; never edit one
that has already run.

### Backups

Dumps land in `./backups` on the server. **Copying them off the server is
not set up yet** (destination still to be decided, technical spec §6).
To restore one:

```sh
gunzip -c backups/<file>.sql.gz | docker compose exec -T postgres psql -U teaching_assistant -d teaching_assistant
```

Restore into an empty database: the dump recreates the tables.

## Local development

See `backend/README.md` and `client/README.md`. In short: run Postgres,
`./gradlew bootRun` in `backend/`, and `npm run dev` in `client/`. The Vite
dev server proxies `/api` to the backend on port 8080.
