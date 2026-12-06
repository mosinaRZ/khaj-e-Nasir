# calendar

The smart calendar of every user (students, guardians, staff).

- `GET /v1/calendar?from=&to=&student=` returns events (default: today + 30 days, max 100 days): class **sessions** (with status/mode/room), **exams**, **assignment deadlines**, **installment due dates** (only for people whose finance the caller may see) and official **holidays**.
- Guardians see their children's events (`student=<childId>` narrows to one child); teachers also see the sessions of the courses they teach.
- All instants are **UTC**; each event also has its `jalali` date string. Clients render with a Jalali library.
- `GET /v1/calendar/ics` exports the same range as an iCalendar file (Google Calendar import).
- The calendar is offline-readable on the client because its sources (sessions, exams, assignments, holidays) are synced by `datasync`.
