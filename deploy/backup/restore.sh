#!/usr/bin/env bash
# Restores an ENCRYPTED database backup made by backup.sh onto a server. ALWAYS rehearse on a test server first.
# Usage: BACKUP_PASSPHRASE_FILE=~/pass.txt ./restore.sh user@server ~/khajenasir-backups/db/mongo-YYYYMMDD-HHMMSS.archive.gz.enc
set -euo pipefail
REMOTE="${1:?usage: restore.sh user@server backup-file}"; FILE="${2:?backup file required}"
REMOTE_DIR="${REMOTE_DIR:-/opt/khajenasir}"
PASS_FILE="${BACKUP_PASSPHRASE_FILE:?set BACKUP_PASSPHRASE_FILE to the file containing the backup passphrase}"
# decrypt locally first so a wrong passphrase aborts before anything is replaced
TMP="$(mktemp)"; trap 'rm -f "$TMP"' EXIT
openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -pass "file:$PASS_FILE" < "$FILE" > "$TMP"
[ -s "$TMP" ] || { echo "decryption produced no data (wrong passphrase?)" >&2; exit 1; }
read -r -p "This REPLACES the database on $REMOTE. Type 'restore' to continue: " ok
[ "$ok" = "restore" ] || { echo "aborted"; exit 1; }
ssh "$REMOTE" "cd $REMOTE_DIR && docker compose exec -T mongo sh -c 'mongorestore --drop --archive --gzip -u \"\$MONGO_INITDB_ROOT_USERNAME\" -p \"\$MONGO_INITDB_ROOT_PASSWORD\" --authenticationDatabase admin'" < "$TMP"
echo "restore finished; restart the API: ssh $REMOTE 'cd $REMOTE_DIR && docker compose restart api'"
