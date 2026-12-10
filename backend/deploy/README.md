# Deployment (single VPS, Docker Compose)

Recommended: Ubuntu 22.04/24.04, **12–16 vCPU** (four simultaneous recorded classes), 16–32 GB RAM, 300–500 GB disk, 1 Gbit port, located in Iran.

1. **Prepare**: install Docker + the compose plugin. Point DNS (`API_DOMAIN`, `LIVE_DOMAIN`) to the server. Open firewall ports: 80, 443, 7881/tcp, 3478/udp, 50000–50200/udp.
2. **Mirrors (Iran)**: Docker Hub/Go proxy may be unreachable. Pre-pull or load the **pinned** images listed in `.env.example` (`MONGO_IMAGE`, `REDIS_IMAGE`, `LIVEKIT_IMAGE`, `EGRESS_IMAGE`, `CADDY_IMAGE`; verify each tag exists before the first deploy) plus `golang:1.22-alpine`, `alpine:3.20`
   from a mirror or `docker save`/`docker load`, and set `GOPROXY` (e.g. `https://goproxy.io,direct`) in `.env`.
3. **Configure**: run `./deploy/gen-secrets.sh` (creates the MongoDB key file and prints strong secrets), then `cp .env.example .env` and set `JWT_SECRET`, `MONGO_ROOT_PASSWORD`, `REDIS_PASSWORD`, `LIVEKIT_API_KEY/SECRET`, domains, explicit `CORS_ORIGINS`, `APP_ENV=production`, `SMS_PROVIDER=arta` + credentials. MongoDB and Redis require passwords and are never published on a host port. Keep `EXPOSE_DOCS=false`. The build needs a committed `go.sum` (`make tidy` once).
4. **Start**: `docker compose up -d --build`. The `mongo-init` job creates the replica set (required for transactions). Check `https://API_DOMAIN/readyz`.
5. **Seed** (once): `docker compose run --rm --entrypoint seed api -first ... -last ... -national-id ... -phone 09... -holidays /app/seed/iran-official-holidays-1405-1406.json`,
   then activate the head with an OTP (`/v1/auth/otp/request` + `/v1/auth/activate`).
6. **LiveKit/TURN**: the compose file embeds a minimal LiveKit config. For clients behind UDP-blocking mobile networks enable TURN/TLS on 443/5349 with a certificate
   for `TURN_DOMAIN` (see the LiveKit docs) and keep `use_external_ip: true` on a server with a public IP. Webhook URL is `http://api:8080/v1/live/webhook`.
7. **Recordings**: Egress writes MP4 files to `./data/recordings` (mounted into the API as `RECORDINGS_DIR`). Files are deleted automatically one week after a course's
   last session. Watch disk usage.
8. **Backups** are AES-256 encrypted (`BACKUP_PASSPHRASE_FILE`, keep the passphrase off the server). From the head's desktop: `deploy/backup/backup.sh user@server` (Linux/macOS/WSL) or `backup.ps1 -PassphraseFile ...` (Windows). Scheduled on the server: `deploy/backup/server-backup.sh` from cron (see the header of the script) so backups do not depend on a desktop being on. Each run is logged and keeps the last 14. `--with-recordings` adds an incremental recordings sync (large). **Rehearse `restore.sh` on a test server** before you need it.
9. **Update**: `git pull && docker compose up -d --build api`. Raise `minAppVersion` in `PUT /v1/settings` only when a breaking client change ships.
