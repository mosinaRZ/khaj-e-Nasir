# Offline-first sync guide (Android / web)

The server is authoritative. Room and MongoDB never sync directly.

1. **Read path** — per collection (`GET /v1/sync/collections`): loop `GET /v1/sync/pull?collection=X&cursor=<last>&limit=200` until `hasMore=false`,
   apply `upsert` (insert/replace by `id`) and `delete` (tombstone) inside one Room transaction, then store `nextCursor`.
   Pull on app start, after login, when the SSE stream reports activity and at most every few minutes in the foreground.
2. **Scope changes**: after a role/enrollment change or when the server returns 403 for a previously visible record, clear the affected tables
   and re-pull from an empty cursor.
3. **Write path** — only attendance can be queued offline. Create a local op `{opId: uuid, type: "attendance.record", payload: {sessionId, entries, clientTime, idempotencyKey}}`,
   show it as "pending", and `POST /v1/sync/push` when online. Per-op result `ok` -> mark done; `error` with a permanent code -> show to the user and drop;
   no result / network error -> retry later with the **same opId** (safe).
4. **Conflicts**: last write wins by server receive order. Edits older than the edit window (default 48 h) are rejected with `edit_window_closed`
   unless the user has `attendance.edit`. Everything is audited.
5. **Online-only features**: finance, user management, live classes, chat sending, grades/points entry.
6. **Time**: store UTC; render Jalali on the client. Use `GET /v1/app/config` (`serverTime`) to detect large clock skew.
7. **Forced update**: handle HTTP 426 `upgrade_required` globally; never retry it.
