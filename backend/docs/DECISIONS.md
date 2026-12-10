# Decisions, deviations and what is NOT verified

## Verification status (read before deploying)
- **Not compiled, not executed.** No Go toolchain or network was available while writing. Offline static checks (`make check`) pass: imports,
  existence of referenced identifiers of internal packages, import cycles, redeclarations, comments on every function, no file over 300 lines,
  balanced brackets, heuristic unused variables. Unit tests exist for the pure logic (Jalali conversion — algorithm cross-checked with an
  independent port, phone/national-ID, JWT, attendance grace rule, installment allocation, payroll lines, version compare, sync cursor, overview progress).
  Expect a handful of compiler fixes on first build (`go vet ./...`), most likely small type or signature slips.
- **Arta SMS**: Arta's API documentation was not reachable. `sms.ArtaProvider` is a generic JSON adapter; adapt the two request builders to the contract in your Arta panel. Register OTP/pattern templates at Arta.
- **LiveKit**: the Twirp/JSON field names (`room_name`, `file_outputs`, `egressInfo.fileResults`, ...) follow LiveKit's protobuf API; verify against the version you deploy. Egress needs Redis (used by LiveKit only).
- **Holidays**: `seed/iran-official-holidays-1405-1406.json` was compiled from web news reports of the official calendar (25 days for 1405, 27 for 1406). Three items are flagged for manual verification (25 Farvardin 1405, Tasua/Ashura 1406 dates, 29 Esfand 1406). Lunar holidays can shift by a day.

## Deliberate deviations from the specification (with reasons)
| Spec | Implemented | Why |
|---|---|---|
| WebSocket for push | **SSE** (`/v1/notifications/stream`) + REST writes | one-way push, no extra dependency, proxy friendly |
| PDF payslips/receipts | printable **HTML** (RTL, Persian digits, Jalali) | reliable Persian PDF needs fonts/shaping; clients print to PDF |
| Excel export | **CSV** with UTF-8 BOM | no heavy dependency; Excel opens it correctly |
| Redis nowhere | Redis only as LiveKit/Egress internal dependency (accepted) | Egress requires it; the app does not use it |
| Mongo<->Room sync | delta sync over the API (`datasync`) | designed in the spec discussion |

## Requirement coverage
| Requirement | Module(s) |
|---|---|
| 1 Attendance/lateness + SMS (student and parent) | `attendance`, `sms` |
| 2 Courses by head/manager/teacher | `courses`, `rbac` |
| 3 Assignments (title/details; grading in person; grades stored) | `grading` |
| 4 Exams (in-person now; online later via `exam-gateway` point) | `exams`, `grading` |
| 5 Virtual class per course | `live`, `sessions` |
| 6 Exam SMS reminders | `exams`, `jobs`, `sms` |
| 7 Head creates managers/teachers; custom roles, finest permissions | `users`, `rbac` |
| 8 Course ads on the home page | `ads` |
| 9 Bulk SMS (with approval and promo/service split) | `sms` |
| 10 Detailed statistics and points | `reports`, `scoring` |
| 11 Registration (staff-created), login, password change, devices | `users`, `auth` |
| 12 "I will be absent at session N" | `attendance` (absence notices) |
| 13 Recording archive (auto, downloadable, purge one week after the course) | `live`, `recordings` |
| 14 Pay/receipts for staff, tuition paid/remaining for students | `payroll`, `finance` |
| 15 Bans from online sessions/exams | `live` (bans) |
| 16 In-app messaging | `messaging`, `announcements` |
| 17 Session planning, topics, numbering | `courses` (patterns), `sessions` |
| 18 My classes (online/in-person, session n, details) | `overview` |
| Head dashboard, expenses, bills, due dates | `finance`, `reports` |
| User list/filters, no self-editing | `users` |
| Security dashboard | `security`, `audit` |
| Course info, monitor, rooms | `courses`, `settings` |
| Points +/-, events (x2), leaderboard for the whole institute | `scoring` |
| Jalali smart calendar, holidays editable | `calendar`, `settings` |
| Time-conflict warnings (rooms, teachers, students) | `scheduling` |
| Max 3 devices, device list, forced logout | `auth`, `security` |
| Forced app update | `appmeta` |
| Parent picks the child at every start | `users` (`/v1/me`), `overview` (`?student=`) |
| Backups with logs, restore script | `deploy/backup` |

## Known limitations / follow-ups
- Online exam system: only the extension points exist (`ExamEvent.kind`, `live.IsBannedFromExams`).
- No SMS delivery-report polling (status is "sent" when the gateway accepts it).
- Rate limiting and the SSE hub are in-memory (single instance by design).
- A retried refresh request after a lost response is treated as token reuse and revokes that session (strict).
- No image thumbnails; profile photos/posters are served as uploaded.
- The `reports` institute dashboard loads up to 100k attendance rows in memory; fine for this size, aggregate in MongoDB if the data grows.
- Seed data for holidays beyond 1406 must be imported by the head each year (`POST /v1/holidays/import`).
