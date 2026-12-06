# attendance

Manual attendance entered by the **teacher or class monitor**; the system derives the status.

- **Grace rule (confirmed):** arriving up to 15 minutes after the start is *present*; after that *late*; `absent` is explicit. The grace value comes from settings. Delay is counted from the session start and always stored.
- `PUT /v1/sessions/{id}/attendance` takes bulk entries `{studentId, absent, delayMinutes, reason}` plus `clientTime` and `idempotencyKey` (offline queue safe). Last write wins (server receive order); every change is audited with before/after.
- Allowed from 30 min before the start; changes after the edit window (default 48 h) need `attendance.edit`.
- Not allowed for suspended/cancelled/not-held sessions.
- **SMS is automatic** for `absent` and `late` (student phone + guardians), de-duplicated per session+student+status, plus an in-app notice.
- **Absence notices** ("I will be absent at session N"): filed by the student/guardian/staff for upcoming sessions; a later absence is marked `excused`.
- Publishes `attendance.recorded` (scoring consumes it).
- Reads: roster of a session (all members with state), student statistics and records.
- LiveKit join logs are informational only and never set attendance.
