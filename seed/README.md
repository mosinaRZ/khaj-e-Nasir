# seed

`iran-official-holidays-1405-1406.json`: official holidays compiled from web reports (verify before relying on it; see `docs/DECISIONS.md`).
Import with `go run ./cmd/seed -holidays seed/...json` or `POST /v1/holidays/import`. The head can edit any holiday afterwards.
