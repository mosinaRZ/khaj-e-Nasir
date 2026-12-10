# exams

In-person exams and the **reminder system**.

- Teachers (`exams.manage`) create an exam: title, Jalali date/time (stored UTC), duration, room, topics, notes, reminder rules.
- **Reminder rules** (`offsetMinutes`, `channels` app/sms, `recipients` students/guardians/both). Defaults come from settings: 72 h before in-app; 24 h and 2 h before in-app + SMS.
- Each reminder is one persistent job (`jobs`, key `exam:{id}:r{i}:{start}`), so restarts never lose or duplicate reminders. Reminders whose time already passed are skipped (never sent late). A job re-checks that the exam is still scheduled at the same time before sending.
- SMS is a **service** SMS using template `exam_reminder`; recipients are de-duplicated by phone (a student without a phone and a guardian with several children get one message).
- **Reschedule / cancel**: pending reminders are cancelled and recreated; students and guardians automatically get an in-app notice + SMS (`exam_rescheduled`, `exam_cancelled`).
- **Checks**: room conflicts block (override with `courses.conflict.override`); holiday and student overlaps are returned as warnings.
- **Cost preview**: create response carries `estimatedSms`; `POST /v1/courses/{id}/exams/estimate` previews before saving.
- Results are recorded in `grading` as `GradeEntry` kind `exam_inperson` with `examId`.
- Future online exams reuse `ExamEvent` (`kind=online`) via the `exam-gateway` extension point.
