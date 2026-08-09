# Backend — Year 4 Teacher Assistant

Spring Boot (Java 21), Postgres, the raw Anthropic Java SDK. See
`../docs/technical-spec.md` for the full architecture.

## Local development

1. **Postgres** — create the role/database once (defaults match
   `application.yml`; override via `DB_HOST`/`DB_PORT`/`DB_NAME`/`DB_USER`/`DB_PASSWORD`
   env vars if yours differ):

   ```sh
   psql -d postgres -c "CREATE ROLE teaching_assistant WITH LOGIN PASSWORD 'changeme';"
   psql -d postgres -c "CREATE DATABASE teaching_assistant OWNER teaching_assistant;"
   ```

2. **API key** — set `ANTHROPIC_API_KEY` (see `../.env.example`). `ddl-auto: update`
   creates the schema automatically on first run — no migration step yet
   (see the note in `application.yml`).

3. **Run**:

   ```sh
   set -a && source ../.env && set +a   # or export ANTHROPIC_API_KEY another way
   ./gradlew bootRun
   ```

   Serves on `:8080`. The client's Vite dev server proxies `/api/*` to it —
   run both together for a working local setup.

## Status

Prototype: the `curriculum` module and the `agent` module's manual
Claude tool-use loop are real and working end-to-end (chat → creates/links
topics, objectives, and lessons → renders them back). `timetable`,
`events`, `assets`, and `delivery` are still empty packages — see
`docs/technical-spec.md` §7 for what's left.
