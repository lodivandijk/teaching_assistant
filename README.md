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

### On the Mac (current home server)

The app runs on the Mac for now, because the Raspberry Pi doesn't have
enough disk space (see "Raspberry Pi" below for the later move). Setup,
deploys, rollback and checks are in `docs/mac-deployment.md`.

The database schema is owned by Flyway. Migrations run automatically when
the app starts, and Hibernate only validates that the entities match. To
change the schema, add a new `V<n>__description.sql` file; never edit one
that has already run.

### Sunday parent update and phone reminders

Every Sunday at 7pm the app drafts the week's WhatsApp update for parents
as a new chat (switch it off in the sidebar). Set `PARENT_UPDATE_CRON` to
change the time. Phone reminders need the app on an **https** address:
iPhone and iPad only allow notifications from a secure site added to the
Home Screen. With Tailscale, `tailscale serve --bg 8080` on the server
gives `https://<machine>.<tailnet>.ts.net`. Open that on the iPad, add it
to the Home Screen, then turn the reminder on from the sidebar.
The same https address also enables the microphone button in the chat
(dictation). Reading replies aloud works on any address.

### Backups

Dumps land in `./backups` on the server. **Copying them off the server is
not set up yet** (destination still to be decided, technical spec §6).
To restore one:

```sh
gunzip -c backups/<file>.sql.gz | docker compose exec -T postgres psql -U teaching_assistant -d teaching_assistant
```

Restore into an empty database: the dump recreates the tables.

## Raspberry Pi

The app runs on the greenhouse Raspberry Pi (`ssh greenhouse-pi`, Tailscale
IP `100.77.67.92`, Debian 13 arm64), next to the greenhouse app. Greenhouse
already uses port 8080, so this app uses **8081**. Deploys are run by hand
from the Mac with `scripts/deploy.sh`; `git push` alone changes nothing on
the Pi.

### One-time setup

1. Check there is room for a second Java app and Postgres:

   ```sh
   ssh greenhouse-pi 'free -h; df -h /'
   ```

2. Install Docker and let the SSH user run it without sudo (log out and
   back in afterwards):

   ```sh
   ssh greenhouse-pi 'curl -fsSL https://get.docker.com | sudo sh && sudo usermod -aG docker $USER'
   ```

3. Create the app directory and its `.env`:

   ```sh
   ssh greenhouse-pi 'sudo mkdir -p /opt/teaching-assistant && sudo chown $USER: /opt/teaching-assistant'
   ssh greenhouse-pi 'nano /opt/teaching-assistant/.env && chmod 600 /opt/teaching-assistant/.env'
   ```

   It needs `ANTHROPIC_API_KEY=...`, `DB_PASSWORD=...` and `APP_PORT=8081`.

Docker starts on boot and the containers restart themselves, so the app
comes back after a reboot.

### Deploy

```sh
./scripts/deploy.sh
```

It refuses to run with uncommitted changes, copies the committed code to
`/opt/teaching-assistant`, builds the image on the Pi and restarts the app.
The first build takes a while on the Pi. A failed build leaves the running
app alone. The database, `.env` and `backups/` are never touched.

### Check

```sh
ssh greenhouse-pi 'cat /opt/teaching-assistant/DEPLOYED_COMMIT.txt'
curl http://100.77.67.92:8081/api/conversations
ssh greenhouse-pi 'cd /opt/teaching-assistant && docker compose logs --tail 100 app'
```

Open `http://100.77.67.92:8081` on the iPad.

### Roll back (one step only)

```sh
ssh greenhouse-pi 'cd /opt/teaching-assistant && docker image tag teaching-assistant-app:previous teaching-assistant-app:latest && docker compose up -d --no-build app'
```

This swaps the app back to the image that ran before the last deploy. It
doesn't undo database migrations, so check whether the release added one
first. The code in `/opt/teaching-assistant` stays at the newer commit
until the next deploy.

## Local development

See `backend/README.md` and `client/README.md`. In short: run Postgres,
`./gradlew bootRun` in `backend/`, and `npm run dev` in `client/`. The Vite
dev server proxies `/api` to the backend on port 8080.
