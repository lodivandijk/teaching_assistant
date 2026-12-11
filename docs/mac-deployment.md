# Running the app on the Mac

The live app runs on Lodi's Mac for now, because the greenhouse Raspberry
Pi doesn't have enough disk space (decisions log, 2026-12-11). Jen opens
it on her iPad over Tailscale. This runbook is written so Claude Code can
follow it on the Mac; steps marked **Lodi** need him to act.

## Rules

- Run the live app only from its own clone at `~/apps/teaching-assistant`,
  never from a development checkout, so unfinished work never goes live.
  Only deploy committed code from `origin/main`.
- Never print, read back or commit `.env`. It holds the Anthropic API key
  and the database password.
- Never run `docker compose down -v` or remove the `postgres-data` volume:
  that deletes all of Jen's planning data.
- Never edit a Flyway migration that has already run.

## First-time setup

1. Check the tools. Docker Desktop, Git and Tailscale must be installed and
   Docker must be running:

   ```sh
   docker info --format '{{.ServerVersion}}' && docker compose version
   git --version
   tailscale ip -4
   ```

   If Docker isn't installed, **Lodi** installs Docker Desktop from
   docker.com. If `docker info` fails, open it with `open -a Docker` and
   wait until it answers.

2. Check that port 8080 is free:

   ```sh
   lsof -nP -iTCP:8080 -sTCP:LISTEN
   ```

   No output means it's free. If something holds it, pick another port
   (such as 8081) and set `APP_PORT` to it in step 4.

3. Clone the repo:

   ```sh
   mkdir -p ~/apps
   git clone https://github.com/lodivandijk/teaching_assistant ~/apps/teaching-assistant
   cd ~/apps/teaching-assistant
   ```

4. Create `.env` with a generated database password, then have **Lodi**
   add the API key:

   ```sh
   cp .env.example .env
   chmod 600 .env
   sed -i '' "s/^DB_PASSWORD=.*/DB_PASSWORD=$(openssl rand -hex 24)/" .env
   open -e .env
   ```

   **Lodi** pastes the Anthropic API key after `ANTHROPIC_API_KEY=`, sets
   `APP_PORT` if step 2 found 8080 taken, and saves. Don't ask for the key
   in chat. Check it's set without printing it:

   ```sh
   grep -q '^ANTHROPIC_API_KEY=sk-' .env && echo "key set" || echo "key missing"
   ```

   Keep the database password: changing it later locks the app out of the
   existing database.

5. Build and start. The first build takes several minutes:

   ```sh
   docker compose up -d --build
   ```

6. Wait for the app to answer. `/api/conversations` reads the database, so
   it only succeeds once the schema is migrated:

   ```sh
   PORT=$(sed -n 's/^APP_PORT=//p' .env); PORT=${PORT:-8080}
   for i in $(seq 1 90); do curl -sf -o /dev/null "http://localhost:$PORT/api/conversations" && echo healthy && break; sleep 2; done
   ```

   If it never becomes healthy, read `docker compose logs --tail 100 app`.

7. Keep it running. **Lodi** does both of these once:
   - Docker Desktop → Settings → General → turn on "Start Docker Desktop
     when you sign in". The containers then restart on their own.
   - Keep the Mac awake while plugged in: `sudo pmset -c sleep 0`.

8. Give Lodi the address for the iPad: `http://<tailscale ip -4>:<port>`.
   He confirms it opens on the iPad (Tailscale must be on there too).

The Mac publishes the port on the home Wi-Fi as well as on Tailscale.

## Deploy a new version

```sh
cd ~/apps/teaching-assistant
git rev-parse --short HEAD > .previous-commit
git pull --ff-only
docker compose up -d --build
```

Then run the health check from step 6. A failed build leaves the running
app alone. The database and `./backups` are kept.

## Roll back one version

```sh
cd ~/apps/teaching-assistant
git checkout "$(cat .previous-commit)"
docker compose up -d --build
```

This doesn't undo database migrations: if the release added a file under
`backend/src/main/resources/db/migration`, ask Lodi before rolling back.
Return to the latest with `git checkout main`.

## Check, logs and stop

```sh
docker compose ps
docker compose logs --tail 100 app
docker compose stop      # stops the app; data is kept
docker compose start
```

## Backups

The `backup` container writes a dump to `~/apps/teaching-assistant/backups`
every night at 02:00 and keeps 14 days. It only runs while the Mac is awake.
To restore one, see "Backups" in `README.md`.
