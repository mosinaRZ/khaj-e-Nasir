# overview

Read model for "my classes" (requirement 18).

- `GET /v1/me/courses[?student=<childId>]` returns one card per course: course info, teacher names, role (student/teacher), **progress** (total, held, held online vs in person, suspended, cancelled, not held, remaining), the **current session** (which session number we are at now), next and last session, and the student's attendance statistics. Guardians pass `student` to focus on one child (the client asks which child on every app start).
- `GET /v1/courses/{id}/overview[?student=]` returns the card plus every session with mode (online/in person), status, topic, holiday flag, recording flag and the student's attendance per session.
- Read-only; composes `courses`, `sessions` and `attendance`.
