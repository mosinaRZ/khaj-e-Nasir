# Architecture

## Modular monolith
One Go binary, one MongoDB database, feature packages under `internal/modules`. A module owns its collections, service, HTTP handler
and README. Modules talk to each other through **small interfaces defined by the consumer** (e.g. `sessions.CourseSource`), wired in
`cmd/server`. Shared data definitions live in `internal/domain` (no logic) so modules never import each other for types. There are no import
cycles (checked by `tools/check_go.py`).

```
HTTP -> httpx.Router (rate limit, bearer auth, Route.Perm + Target) -> handler -> service -> mongox.Store[T] -> MongoDB
                                                         \-> events.Bus (sync, best effort) -> scoring, rbac, auth, recordings, payroll
                                                         \-> jobs.Scheduler (persistent timers) -> exam reminders, recording purge
                                                         \-> sms outbox worker -> Arta
LiveKit server -- webhooks --> live module --> Egress recording --> disk --> recordings module
```

## Layers inside a module
`handler.go` (HTTP, DTOs, permission checks that depend on the body) -> `service*.go` (business rules) -> `mongox.Store[T]` (generic
repository with soft delete, optimistic version, delta-sync fields). Pure functions (attendance status, payroll lines, installment
allocation, version compare, cursor) are isolated and unit-tested.

## Authorization
Every route declares `Perm` and optionally `Target` (organisation, course or person). `rbac.Can` combines role assignments and direct
grants, each with a scope (`org`, `course:<id>`, `self`). `self` covers the user's own data, their children's, and courses they/their
children belong to. Nobody can grant a permission they do not hold. See `internal/modules/rbac/README.md`.

## Data conventions
- IDs: 32-char sortable hex strings. Times: UTC. Jalali only for display and month-based business rules.
- Money: `int64` rials. Soft delete everywhere (`deletedAt`); financial, score and audit records are append-only (reversal entries).
- Every entity embeds `mongox.Base` (`createdAt`, `updatedAt`, `version`, `deletedAt`) which also powers delta sync.

## Background work (no Redis)
`jobs.Scheduler` stores timers in MongoDB (idempotent by key, retries, stuck-job recovery). `sms` has its own outbox worker with retries.
Both run in the API process; running two API instances is safe for jobs/SMS (atomic claims) but the in-memory rate limiter and the SSE hub
are per-instance (single VPS by design).

## Capacity (about 500 students, up to 4 simultaneous classes of 15)
The API and MongoDB need little. The bottleneck is **recording CPU** (room-composite egress, roughly 2–6 cores per recording): plan 12–16 vCPU
for four simultaneous recorded classes, or lower the egress preset. Disk: ~400–800 MB per recorded hour; files are removed one week after
a course's last session.
