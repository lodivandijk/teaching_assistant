#!/bin/sh
# Nightly pg_dump of the app database, run by the `backup` service in
# docker-compose.yml (docs/technical-spec.md §6). Writes compressed dumps to
# /backups (the host's ./backups folder) and keeps the last $KEEP_DAYS days.
# Copying ./backups off the server is still to be set up; this script only
# covers the on-box half.
#
# Restore: gunzip -c backups/<file>.sql.gz | docker compose exec -T postgres \
#            psql -U "$DB_USER" -d "$DB_NAME"
set -eu

KEEP_DAYS="${KEEP_DAYS:-14}"
BACKUP_HOUR="${BACKUP_HOUR:-2}"

backup() {
	file="/backups/${PGDATABASE}-$(date +%Y-%m-%d_%H%M).sql.gz"
	if pg_dump --no-owner | gzip > "$file.partial"; then
		mv "$file.partial" "$file"
		echo "$(date -Iseconds) backup written: $file"
	else
		rm -f "$file.partial"
		echo "$(date -Iseconds) backup FAILED" >&2
	fi
	find /backups -name '*.sql.gz' -mtime +"$KEEP_DAYS" -delete
}

until pg_isready -q; do sleep 2; done

while true; do
	# Sleep until the next BACKUP_HOUR:00, then dump.
	now=$(date +%s)
	today=$(date +%Y-%m-%d)
	next=$(date -d "$today $BACKUP_HOUR:00:00" +%s)
	[ "$next" -le "$now" ] && next=$((next + 86400))
	sleep $((next - now))
	backup
done
