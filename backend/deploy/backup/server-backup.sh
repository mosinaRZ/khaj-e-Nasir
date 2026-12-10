#!/usr/bin/env bash
# Scheduled backup that runs ON THE SERVER (cron), so backups do not depend on
# the head's desktop being switched on. Dumps are encrypted with AES-256.
# NOTE: the passphrase file lives on the same machine, so this protects the
# backup folder against being copied or leaked, not against a full compromise
# of the server. Also pull copies off-server with backup.sh.
#
# Cron example (daily at 03:30):
#   30 3 * * * /opt/khajenasir/deploy/backup/server-backup.sh >> /var/log/khajenasir-backup.log 2>&1
set -euo pipefail
APP_DIR="${APP_DIR:-/opt/khajenasir}"
OUT_DIR="${OUT_DIR:-$APP_DIR/backups}"
PASS_FILE="${BACKUP_PASSPHRASE_FILE:-$APP_DIR/deploy/secrets/backup-passphrase}"
KEEP="${KEEP:-14}"
[ -s "$PASS_FILE" ] || { echo "missing passphrase file $PASS_FILE" >&2; exit 1; }
umask 077
mkdir -p "$OUT_DIR"
STAMP="$(date +%Y%m%d-%H%M%S)"
cd "$APP_DIR"
docker compose exec -T mongo sh -c 'mongodump --db=khajenasir --archive --gzip -u "$MONGO_INITDB_ROOT_USERNAME" -p "$MONGO_INITDB_ROOT_PASSWORD" --authenticationDatabase admin' \
  | openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -pass "file:$PASS_FILE" > "$OUT_DIR/mongo-$STAMP.archive.gz.enc"
[ -s "$OUT_DIR/mongo-$STAMP.archive.gz.enc" ] || { echo "dump is empty" >&2; exit 1; }
tar -czf - data/uploads | openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -pass "file:$PASS_FILE" > "$OUT_DIR/uploads-$STAMP.tar.gz.enc"
ls -1t "$OUT_DIR"/mongo-*.enc | tail -n +$((KEEP + 1)) | xargs -r rm -f
ls -1t "$OUT_DIR"/uploads-*.enc | tail -n +$((KEEP + 1)) | xargs -r rm -f
echo "$(date '+%F %T') backup ok: $STAMP"
