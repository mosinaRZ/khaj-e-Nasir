# datasync

Delta synchronization for the Offline-First clients (Room <-> API; the server is authoritative and Room never talks to MongoDB directly).

**Pull** `GET /v1/sync/pull?collection=<name>&cursor=<c>&limit=200`
- Returns `changes` (`upsert` with data, or `delete` tombstone for soft-deleted records), `nextCursor` and `hasMore`. The cursor is `(updatedAt, id)`, so pagination is stable. Start with an empty cursor; loop while `hasMore`.
- Collections: courses, sessions, assignments, exams, attendance, absence_notices, grades, scores, announcements, holidays, rooms, terms, notifications, conversations, messages (`GET /v1/sync/collections`).
- **Scoping**: every collection is filtered per user (a student gets only own/children's records and their courses; teachers also get the courses they teach; org-level permission holders get everything). If permissions change, the client re-pulls and drops what it can no longer see (the next full pull will not contain it; clients should clear and re-sync after a role change event).

**Push** `POST /v1/sync/push {ops:[{opId, type, payload}]}`
- Only attendance is writable offline (`attendance.record`; handler registered in `cmd/server`). Finance, user management and live classes are online-only.
- Each op is **idempotent per (user, opId)**: a retry returns the stored result. Conflicts use *last write wins* by server receive order; the audit log keeps before/after.
- Per-op results: `{opId, status: ok|error, code, error}`; permanent errors are stored and should not be retried, `internal` errors may be.

See `docs/SYNC.md` for client guidance.
