#!/bin/bash
# Deploys the committed HEAD to the Raspberry Pi over Tailscale: copies the
# source to /opt/teaching-assistant, builds the image there and restarts the
# app with Docker Compose. Postgres data, .env and backups/ on the Pi are left
# alone. Refuses to run from a dirty working tree so every deployment is
# traceable to one commit. One-time Pi setup: README.md, "Raspberry Pi".
set -euo pipefail

PI_HOST="${PI_HOST:-greenhouse-pi}"
PI_APP_DIR="/opt/teaching-assistant"

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

if [ -n "$(git status --porcelain)" ]; then
  echo "ERROR: working tree has uncommitted changes. Commit or stash before deploying." >&2
  exit 1
fi

COMMIT_SHA=$(git rev-parse HEAD)
COMMIT_SHORT=$(git rev-parse --short HEAD)
BRANCH=$(git branch --show-current)

echo "==> Deploying commit $COMMIT_SHORT ($BRANCH) to $PI_HOST"

echo "==> Copying source to the Pi"
git archive --format=tar HEAD | ssh "$PI_HOST" "cat > $PI_APP_DIR/release.tar"

echo "==> Building and restarting on the Pi (the first build takes a while)"
ssh "$PI_HOST" bash -s -- "$PI_APP_DIR" "$COMMIT_SHA" "$BRANCH" <<'REMOTE_SCRIPT'
set -euo pipefail
cd "$1"
COMMIT_SHA="$2"
BRANCH="$3"

if [ ! -f .env ]; then
  echo "ERROR: $PWD/.env is missing. See README.md, \"Raspberry Pi\"." >&2
  exit 1
fi

# Replace every tracked top-level path with the new release. .env, backups/
# and DEPLOYED_COMMIT.txt aren't in the archive, so they stay.
tar -tf release.tar | cut -d/ -f1 | sort -u | xargs rm -rf
tar -xf release.tar
rm release.tar

OLD_IMAGE=$(docker image inspect -f '{{.Id}}' teaching-assistant-app:latest 2> /dev/null || true)

# A failed build stops here and leaves the running app and the rollback
# image untouched.
docker compose -p teaching-assistant build app

# The image that was running becomes the rollback target.
if [ -n "$OLD_IMAGE" ]; then
  docker image tag "$OLD_IMAGE" teaching-assistant-app:previous
fi
docker compose -p teaching-assistant up -d

cat > DEPLOYED_COMMIT.txt <<EOF
commit: $COMMIT_SHA
branch: $BRANCH
deployed_at: $(date -Is)
EOF

APP_PORT=$(sed -n 's/^APP_PORT=//p' .env)
APP_PORT="${APP_PORT:-8080}"

echo "==> Waiting for the app on port $APP_PORT"
# /api/conversations reads the database, so it only answers once Flyway has
# migrated and Hibernate has validated the schema.
for i in $(seq 1 90); do
  if curl -sf "http://localhost:$APP_PORT/api/conversations" > /dev/null 2>&1; then
    echo "App healthy."
    exit 0
  fi
  sleep 2
done

echo "ERROR: app did not become healthy in 3 minutes. Check: cd $PWD && docker compose logs --tail 100 app" >&2
exit 1
REMOTE_SCRIPT

echo "==> Deployment complete: $COMMIT_SHORT ($BRANCH)"
echo "Open: http://100.77.67.92:8081"
