# cmd/server

Composition root. `core.go` (users, rbac, auth, sms, jobs), `academic.go` (courses ... exams), `ops.go` (live ... overview), `routes.go` (middleware + routes),
`bootstrap.go` (indexes + default data), `push.go` (offline-writable operations), `main.go` (HTTP server, graceful shutdown; `WriteTimeout=0` for SSE and downloads).
Adding a module = construct it in one of the `build*` functions, add its `Routes()` in `routes.go` and its `EnsureIndexes` in `bootstrap.go`.
