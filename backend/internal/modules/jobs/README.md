# jobs

Persistent scheduler (MongoDB, no Redis).

- Collection: `scheduled_jobs`; each job has a unique `key`, so `Schedule` is idempotent (reschedules instead of duplicating).
- `Register(kind, handler)`, `Schedule(ctx, kind, key, runAt, payload)`, `CancelPrefix(ctx, prefix)`.
- The worker polls every 10 s, claims jobs atomically, retries failures with linear backoff (max 5 attempts) and recovers jobs stuck in `running` for over 5 minutes.
- Used by: `exams` (reminders), `recordings` (purge + purge notice).
