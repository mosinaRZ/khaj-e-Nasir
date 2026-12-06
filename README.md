# خواجه نصیر من — Backend

Go backend of the **"Khajenasir Man"** smart institute app: users and fine-grained roles, courses and sessions with
conflict detection, manual attendance with automatic SMS, scoring and leaderboard, assignments/grades, in-person exam
reminders, LiveKit online classes with automatic recording, chat, announcements, ads, finance (recording only, no gateway),
payroll with head approval, reports, a security dashboard, offline-first delta sync and a Jalali calendar.

> **Read this first — status of this code**
> It was written without a Go toolchain and **has not been compiled or run**. Static checks passed (`make check`: imports,
> declared identifiers, import cycles, comments, file size), and the pure-logic unit tests were reasoned through, but you must run
> `go mod tidy && go vet ./... && go test ./...` first and fix whatever the compiler reports. The first run is expected to need a few small
> fixes. See `docs/DECISIONS.md` for what is verified and what is not (Arta SMS API, LiveKit JSON field names).

## Stack
Go 1.22 (standard `net/http` router, no web framework) · MongoDB 7 (single-node replica set) · self-hosted LiveKit + Egress (+ Redis used only by LiveKit) ·
SMS provider Arta · SSE for realtime · OpenAPI generated from the route table.
Only two third-party Go dependencies: the MongoDB driver and `golang.org/x/crypto` (Argon2id).

## Quick start (development)
```bash
cp .env.example .env            # SMS_PROVIDER=log prints OTP codes in the server log
docker run -d --name mongo -p 27017:27017 mongo:7 --replSet rs0
docker exec mongo mongosh --eval 'rs.initiate({_id:"rs0",members:[{_id:0,host:"localhost:27017"}]})'
export $(grep -v '^#' .env | xargs) MONGO_URI='mongodb://localhost:27017/?replicaSet=rs0' UPLOADS_DIR=./data/uploads RECORDINGS_DIR=./data/recordings
go mod tidy                     # needs a reachable Go proxy (use GOPROXY=https://goproxy.io,direct in Iran)
go run ./cmd/seed -first Ali -last Rezaei -national-id 0499370899 -phone 09120000000 -holidays seed/iran-official-holidays-1405-1406.json
go run ./cmd/server             # http://localhost:8080  (GET /healthz, /v1/openapi.json)
```
Then activate the head: `POST /v1/auth/otp/request {"phone":"09120000000","purpose":"activate"}`, read the code in the log, and
`POST /v1/auth/activate {"phone":...,"otp":"123456","newPassword":"...","device":{"name":"dev","platform":"web"}}`.

Production: see `deploy/README.md` (Docker Compose on one VPS: API, MongoDB, LiveKit, Egress, Caddy).

## Layout
```
cmd/server        composition root (wiring, routes, workers)      cmd/seed   first-install seeding
internal/config   environment configuration
internal/domain   entity types, enums, permission keys (no logic)
internal/pkg      jalali, phone, national ID, argon2id, HS256 JWT, ids, time (Tehran)
internal/platform apperr, authctx, httpx (router + middleware + OpenAPI), mongox (generic store), events, storage, livekit
internal/modules  one package per feature — each has its own README.md
deploy/           compose files, LiveKit config notes, backup/restore scripts   seed/  Iranian holidays 1405–1406
docs/             ARCHITECTURE, CONVENTIONS, SYNC, DECISIONS                     tools/ offline static checks
```
Modules: `users auth rbac audit settings scheduling courses sessions attendance scoring grading exams jobs sms live recordings messaging
notifications announcements ads finance payroll reports security datasync appmeta calendar overview`.

## Commands
`make check` (offline checks) · `make tidy build test vet` · `make run` · `make seed` · `make up` (full stack).

## Requirement coverage
See the table in `docs/DECISIONS.md` (every agreed feature → module).
