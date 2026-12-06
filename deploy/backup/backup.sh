#!/usr/bin/env bash
# Backup script run from the HEAD'S DESKTOP (Linux/macOS/WSL/Git-Bash).
# It pulls a MongoDB dump over SSH, ENCRYPTS it with AES-256 before it touches
# the disk, and optionally syncs recordings incrementally. Every run is logged.
#
# Usage:   ./backup.sh user@server [--with-recordings] [--keep 14]
# Config:  BACKUP_DIR (default ~/khajenasir-backups), REMOTE_DIR (default /opt/khajenasir),
#          BACKUP_PASSPHRASE_FILE (REQUIRED: a file holding the passphrase; keep it
#          somewhere other than the backup folder, e.g. a password manager export)
set -euo pipefail

REMOTE="${1:?usage: backup.sh user@server [--with-recordings] [--keep N]}"; shift || true
WITH_REC=0; KEEP=14
while [ $# -gt 0 ]; do
  case "$1" in
    --with-recordings) WITH_REC=1 ;;
    --keep) KEEP="$2"; shift ;;
  esac
  shift
done
BACKUP_DIR="${BACKUP_DIR:-$HOME/khajenasir-backups}"
REMOTE_DIR="${REMOTE_DIR:-/opt/khajenasir}"
PASS_FILE="${BACKUP_PASSPHRASE_FILE:?set BACKUP_PASSPHRASE_FILE to a file containing the backup passphrase}"
[ -s "$PASS_FILE" ] || { echo "passphrase file is missing or empty: $PASS_FILE" >&2; exit 1; }
STAMP="$(date +%Y%m%d-%H%M%S)"
LOG="$BACKUP_DIR/backup.log"
mkdir -p "$BACKUP_DIR/db" "$BACKUP_DIR/recordings"
umask 077

log() { echo "$(date '+%F %T') $*" | tee -a "$LOG"; }
trap 'log "FAILED (exit $?)"' ERR

# encrypt reads plaintext on stdin and writes AES-256 ciphertext on stdout
encrypt() { openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -pass "file:$PASS_FILE"; }

log "start db dump from $REMOTE"
OUT="$BACKUP_DIR/db/mongo-$STAMP.archive.gz.enc"
ssh "$REMOTE" "cd $REMOTE_DIR && docker compose exec -T mongo sh -c 'mongodump --db=khajenasir --archive --gzip -u \"\$MONGO_INITDB_ROOT_USERNAME\" -p \"\$MONGO_INITDB_ROOT_PASSWORD\" --authenticationDatabase admin'" | encrypt > "$OUT"
[ -s "$OUT" ] || { log "dump is empty"; exit 1; }
log "db dump ok (encrypted): $(du -h "$OUT" | cut -f1) -> $OUT"

# also keep the uploads (profile photos, assignment files, posters)
ssh "$REMOTE" "cd $REMOTE_DIR && tar -czf - data/uploads" | encrypt > "$BACKUP_DIR/db/uploads-$STAMP.tar.gz.enc"
log "uploads archived (encrypted)"

if [ "$WITH_REC" = "1" ]; then
  log "syncing recordings (incremental)"
  rsync -a --partial -e ssh "$REMOTE:$REMOTE_DIR/data/recordings/" "$BACKUP_DIR/recordings/"
  log "recordings synced: $(du -sh "$BACKUP_DIR/recordings" | cut -f1)"
fi

ls -1t "$BACKUP_DIR"/db/mongo-*.archive.gz.enc | tail -n +$((KEEP + 1)) | xargs -r rm -f
ls -1t "$BACKUP_DIR"/db/uploads-*.tar.gz.enc | tail -n +$((KEEP + 1)) | xargs -r rm -f
log "done (kept the last $KEEP database backups)"
