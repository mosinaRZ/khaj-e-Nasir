# courses

Courses, weekly schedule patterns and enrollment.

- Collections: `courses`, `schedule_patterns`, `enrollments` (unique per course+student).
- A course has teachers, class monitors (must be enrolled students), a default room and a capacity.
- Teachers/monitors automatically receive the `teacher` / `monitor` role **scoped to the course** (`rbac.EnsureAssignment`); removing them removes the role.
- Adding students checks capacity and **student schedule conflicts** (warning): `409 schedule_conflict` with the conflicts, resend with `force=true` to confirm. `POST .../members/check` previews without changing anything.
- Withdrawal keeps history (`status=withdrawn`). Archiving is soft.
- Patterns (weekday set, HH:MM Tehran time, date range, room, teacher, mode) are turned into sessions by the `sessions` module.
- Exposed to other modules: `IsMember`, `MemberIDs`, `CourseIDsOf`, `TeachingCourseIDs`, `VisibleCourseIDs`.

Key endpoints: `POST/GET /v1/courses`, `GET/PATCH /v1/courses/{id}`, `PUT .../teachers`, `PUT .../monitors`, `GET/POST/DELETE .../members`, `POST/GET/PATCH/DELETE .../patterns`.
