# reports

Statistics and exports.

| Endpoint | Who |
|---|---|
| `GET /v1/students/{id}/report` | the student, guardians, staff with `reports.view` (finance block only with `finance.payments.view`) |
| `GET /v1/courses/{id}/report` | course staff only (needs `reports.view` **and** attendance/grade/score rights; students never see classmates) |
| `GET /v1/reports/institute` | head/managers (`reports.view` org): user counts, active courses, today's sessions, 30-day session outcomes and attendance rate, low-attendance students |
| `GET /v1/reports/teacher` | any user; returns the courses they teach/monitor with progress and attendance |
| `GET /v1/reports/export/{course,leaderboard,payments}` | `reports.export` (payments also need `finance.payments.view`) |

Student report: per-course attendance, grade average and session progress, overall attendance, institute rank and distance from the average (all-time and current term).
CSV files are UTF-8 with BOM so Excel shows Persian text. **XLSX/PDF are not generated server-side** (clients can render PDF; XLSX can be added with a library later).
