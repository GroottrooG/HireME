#!/usr/bin/env bash
# Nightly MongoDB backup on the production VM (KAN-21). Cron runs it; see docs/deploy.md, "Backups".
#
#   ./mongo-backup.sh                 one backup now
#
# Settings, all optional, as environment variables:
#   HIREME_DIR     the folder with docker-compose.prod.yml          (default: ~/hireme)
#   BACKUP_DIR     where the archives go                            (default: ~/backups/hireme)
#   KEEP_DAYS      archives older than this are deleted             (default: 7)
#   RCLONE_REMOTE  if set, each archive is also copied there, off the VM, e.g. "oci:hireme-backups"

# Stop at the first failed command, at an unset variable, and when any command in a pipe fails. Without them, a
# failed dump could still delete the old archives below, and nobody is watching at 3 a.m.
set -euo pipefail

HIREME_DIR="${HIREME_DIR:-$HOME/hireme}"
BACKUP_DIR="${BACKUP_DIR:-$HOME/backups/hireme}"
KEEP_DAYS="${KEEP_DAYS:-7}"
RCLONE_REMOTE="${RCLONE_REMOTE:-}"

archive="$BACKUP_DIR/hireme-$(date -u +%Y-%m-%dT%H%M%SZ).archive.gz"
mkdir -p "$BACKUP_DIR"

# mongodump runs inside the mongodb container, so nothing is installed on the VM. It writes one gzipped archive to
# stdout. -T: no terminal, because cron has none. Written to a .partial file first, so a dump that fails halfway
# never looks like a finished backup.
docker compose -f "$HIREME_DIR/docker-compose.prod.yml" exec -T mongodb \
    mongodump --db=hireme --archive --gzip --quiet > "$archive.partial"

# A dump that "succeeds" but writes nothing is worse than a failure: it looks fine until the day you need it.
if [[ ! -s "$archive.partial" ]]; then
    echo "$(date -u +%FT%TZ) backup FAILED: the archive is empty" >&2
    rm -f "$archive.partial"
    exit 1
fi
mv "$archive.partial" "$archive"

# A copy on the same disk dies with the disk. Oracle Object Storage is in the free tier; rclone speaks to it.
if [[ -n "$RCLONE_REMOTE" ]]; then
    rclone copy "$archive" "$RCLONE_REMOTE"
fi

# Only now, after a good backup, delete the old ones. Never touches anything but our own archives.
find "$BACKUP_DIR" -name 'hireme-*.archive.gz' -mtime +"$KEEP_DAYS" -delete

echo "$(date -u +%FT%TZ) backup OK: $archive ($(du -h "$archive" | cut -f1))${RCLONE_REMOTE:+, copied to $RCLONE_REMOTE}"
