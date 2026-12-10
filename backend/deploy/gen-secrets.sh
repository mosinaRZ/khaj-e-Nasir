#!/usr/bin/env bash
# Creates the MongoDB replica-set key file (required because authentication is
# enabled) and prints strong random values for the secrets of .env.
# Usage: ./deploy/gen-secrets.sh   (run once, from the project root)
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p secrets
if [ ! -f secrets/mongo-keyfile ]; then
  openssl rand -base64 756 > secrets/mongo-keyfile
  chmod 400 secrets/mongo-keyfile
  # the mongo image runs as uid/gid 999 and refuses key files owned by others
  chown 999:999 secrets/mongo-keyfile 2>/dev/null || echo "run: sudo chown 999:999 deploy/secrets/mongo-keyfile"
  echo "created deploy/secrets/mongo-keyfile"
else
  echo "deploy/secrets/mongo-keyfile already exists, left untouched"
fi
echo
echo "Put these in .env (URL-safe, no special characters):"
echo "JWT_SECRET=$(openssl rand -hex 32)"
echo "MONGO_ROOT_PASSWORD=$(openssl rand -hex 24)"
echo "REDIS_PASSWORD=$(openssl rand -hex 24)"
echo "LIVEKIT_API_SECRET=$(openssl rand -hex 32)"
echo "BACKUP_PASSPHRASE (keep it OUTSIDE the server): $(openssl rand -hex 32)"
