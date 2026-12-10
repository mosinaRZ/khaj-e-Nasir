# grading

Assignments and grades.

- **Assignments** have only a title, description, optional due date/session and up to 5 attachments (PDF/PNG/JPEG/WebP, 5 MiB each). **Students do not submit in the app**; grading happens in person.
- **Grades** (`GradeEntry`): the teacher records each student's result (`score`, `maxScore` default 20, `kind` = assignment | exam_inperson | other, optional `delivered` flag). Entries linked to an assignment/exam are upserted per student. Editing a recorded grade requires `grades.edit` and a reason; before/after values go to the audit log.
- Publishes `grade.recorded`; scoring uses the `delivered` flag for automatic points. Students and guardians get an in-app notice for new assignments and grades.
- Privacy: listing a course's grades returns everyone's grades only to staff (`grades.record`); students/guardians see only their own/children's.

Endpoints: `POST/GET /v1/courses/{id}/assignments`, `GET/PATCH /v1/assignments/{id}`, attachments upload/download, `PUT/GET /v1/courses/{id}/grades`, `PATCH /v1/grades/{id}`, `GET /v1/students/{id}/grades`.
