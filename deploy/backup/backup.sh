#!/usr/bin/env bash
# Backup script run from the HEAD'S DESKTOP (Linux/macOS/WSL/Git-Bash).
# It pulls a MongoDB dump over SSH (plain, unencrypted: accepted decision)
# and optionally syncs recordings incrementally. Every run is logged.
#
# Usage:   ./backup.sh user@server [--with-recordings] [--keep 14]
# Config:  BACKUP_DIR (default ~/khajenasir-backups), REMOTE_DIR (default /opt/khajenasir)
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
STAMP="$(date +%Y%m%d-%H%M%S)"
LOG="$BACKUP_DIR/backup.log"
mkdir -p "$BACKUP_DIR/db" "$BACKUP_DIR/recordings"

log() { echo "$(date '+%F %T') $*" | tee -a "$LOG"; }
trap 'log "FAILED (exit $?)"' ERR

log "start db dump from $REMOTE"
OUT="$BACKUP_DIR/db/mongo-$STAMP.archive.gz"
ssh "$REMOTE" "cd $REMOTE_DIR && docker compose exec -T mongo mongodump --db=khajenasir --archive --gzip" > "$OUT"
[ -s "$OUT" ] || { log "dump is empty"; exit 1; }
log "db dump ok: $(du -h "$OUT" | cut -f1) -> $OUT"

# also keep the uploads (profile photos, assignment files, posters)
ssh "$REMOTE" "cd $REMOTE_DIR && tar -czf - data/uploads" > "$BACKUP_DIR/db/uploads-$STAMP.tar.gz"
log "uploads archived"

if [ "$WITH_REC" = "1" ]; then
  log "syncing recordings (incremental)"
  rsync -a --partial -e ssh "$REMOTE:$REMOTE_DIR/data/recordings/" "$BACKUP_DIR/recordings/"
  log "recordings synced: $(du -sh "$BACKUP_DIR/recordings" | cut -f1)"
fi

ls -1t "$BACKUP_DIR"/db/mongo-*.archive.gz | tail -n +$((KEEP + 1)) | xargs -r rm -f
ls -1t "$BACKUP_DIR"/db/uploads-*.tar.gz | tail -n +$((KEEP + 1)) | xargs -r rm -f
log "done (kept the last $KEEP database backups)"
