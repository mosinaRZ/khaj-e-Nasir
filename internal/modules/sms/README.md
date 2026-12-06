# sms

SMS queue, templates, bulk batches and provider adapters.

- Collections: `sms_outbox`, `sms_templates`, `sms_batches`, `sms_optouts`.
- **Service** SMS (OTP, attendance, reminders) and **promo** SMS are separate categories. Promo adds an opt-out footer and skips opted-out numbers.
- Every message is stored in the outbox first; a worker delivers ~10 msg/s with retries (1, 5, 15, 30, 60 min; max 5 attempts). `DedupeKey` guarantees a message is queued once (e.g. attendance edits never resend the same notice).
- OTP is sent immediately (`SendOTP`) and logged without the code.
- Bulk: `POST /v1/sms/bulk` resolves users/courses (+ guardians) to distinct phones, supports `dryRun` (cost preview), and holds messages for approval when `bulkSmsApproval` is on (`sms.bulk.approve`). Permissions are checked for every course (course scope) and user (person scope) in the audience.
- Providers: `log` (development) and `arta`. **The Arta adapter is a generic JSON adapter**: adapt `ArtaProvider` to your panel's API contract before production. Pattern (template) messages are used when a template has `providerTemplateId`.
- Templates seeded on first start: otp, attendance_absent/late, session_suspended/cancelled, exam_reminder/rescheduled/cancelled. Register matching pattern templates at Arta ahead of time.
