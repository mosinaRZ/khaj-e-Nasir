#!/usr/bin/env bash
# Restores a database backup made by backup.sh onto a server. ALWAYS rehearse on a test server first.
# Usage: ./restore.sh user@server ~/khajenasir-backups/db/mongo-YYYYMMDD-HHMMSS.archive.gz
set -euo pipefail
REMOTE="${1:?usage: restore.sh user@server backup-file}"; FILE="${2:?backup file required}"
REMOTE_DIR="${REMOTE_DIR:-/opt/khajenasir}"
read -r -p "This REPLACES the database on $REMOTE. Type 'restore' to continue: " ok
[ "$ok" = "restore" ] || { echo "aborted"; exit 1; }
ssh "$REMOTE" "cd $REMOTE_DIR && docker compose exec -T mongo mongorestore --drop --archive --gzip" < "$FILE"
echo "restore finished; restart the API: ssh $REMOTE 'cd $REMOTE_DIR && docker compose restart api'"
