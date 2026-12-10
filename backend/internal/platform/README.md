# platform

Technical building blocks shared by modules.

| Package | Purpose |
|---|---|
| `apperr` | Application error type (HTTP status + stable code); services return it, `httpx` renders it |
| `authctx` | Principal, request metadata, permission `Target`, `Authorizer` interface (no other dependencies) |
| `httpx` | Router with declarative `Route{Perm, Target, Public, Limit}`, middleware (request ID, recover, log, CORS, security headers, rate limit), JSON helpers, OpenAPI generator |
| `mongox` | `Store[T]` generic repository (soft delete, versioning, pagination, aggregation), index builders, counters, transactions |
| `events` | Synchronous in-process event bus and event payloads |
| `storage` | Safe local file storage (path traversal protection, size limits, Range-capable serving) |
| `livekit` | Dependency-free LiveKit client: join tokens, server API (kick, mute, room, egress), webhook verification |
