# notifications

In-app notifications plus a realtime channel using **Server-Sent Events**.

- Collection: `notifications`.
- `Service.Notify(ctx, userIDs, Notice)` stores and pushes; `Service.Push` is realtime-only (chat messages).
- Endpoints: list, unread count, mark read, mark all read, `GET /v1/notifications/stream` (SSE).
- SSE was chosen over WebSocket: push is one-way, it needs no extra dependency and works through proxies. Writes use normal REST calls.
- `EventSource` in browsers cannot send headers, so the stream route also accepts `?access_token=`.
- The HTTP server must run with `WriteTimeout = 0` (see `cmd/server`).
