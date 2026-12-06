# API conventions

- Base path `/v1`; JSON; UTF-8; timestamps RFC3339 UTC. The generated contract is at `GET /v1/openapi.json` (paths, operations, permissions);
  request/response shapes are described in each module's README and the Go DTOs.
- **Auth**: `Authorization: Bearer <accessToken>` (15 min). Refresh with `POST /v1/auth/refresh` (rotating token). SSE: `GET /v1/notifications/stream?access_token=`.
- **Headers** sent by clients: `X-App-Platform: android|web`, `X-App-Version: 1.4.0` (forced-update gate), optional `X-Request-ID`.
- **Errors**: `{"error": {"code": "forbidden", "message": "...", "details": ...}}` with HTTP status. Stable `code` values drive client localisation
  (`invalid_credentials`, `account_locked`, `device_limit`, `otp_required`, `schedule_conflict`, `capacity_exceeded`, `overpayment`, `version_conflict`,
  `upgrade_required`, `recording_purged`, ...). Messages are English.
- **Pagination**: `?page=1&limit=50` -> `{items, total, page, limit}` (max limit 200). Some lists return `{items}` only.
- **Partial updates**: `PATCH` with only the fields to change. Corrections of money/points use `.../reverse` endpoints, never edits.
- **Conflicts that need confirmation** (`409 schedule_conflict`) are retried by the client with `force: true` (student overlaps) or by users who hold
  `courses.conflict.override` (room/teacher overlaps).
- **Dates in requests**: instants as RFC3339; pure dates as `YYYY-MM-DD` Gregorian (clients convert from Jalali). Responses add Jalali strings where useful.
- Persian digits are produced only in server-rendered HTML (receipts, payslips) and SMS; JSON uses ASCII digits.
