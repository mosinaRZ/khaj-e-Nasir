# sessions

Meetings of a course.

**Status machine** (`status.go`):
`planned -> in_progress | held | suspended | cancelled | not_held`, `in_progress -> held | not_held | cancelled`, `suspended -> planned | cancelled`. `held`, `cancelled` and `not_held` are terminal. `not_held` requires `fault` = `teacher` | `institute` (drives payroll).

**Generation**: `POST /v1/courses/{id}/sessions/generate {patternId, force}` expands the pattern (weekdays, HH:MM Tehran time, date range), numbers sessions sequentially, is idempotent per (pattern, start time), flags sessions on holidays (`holidayTitle`) **without suspending them**, and blocks on room/teacher conflicts (409 `schedule_conflict`; `force` needs `courses.conflict.override`).

**Makeup**: a new session that keeps the original's number (`isMakeup`, `makeupOf`).

**Notifications**: suspending/cancelling always creates in-app notifications for students and guardians; SMS only when `notify=true` (deduplicated per session+status).

**Events**: publishes `session.changed` and `course.sessions.changed` (used by recordings, payroll, attendance).

Exposes `TargetFromPath` so other modules can protect `/v1/sessions/{id}/...` routes with course-scoped permissions.
