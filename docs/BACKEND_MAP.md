# نگاشت ماژول‌های بک‌اند به کلاینت

| ماژول بک‌اند (`internal/modules`) | ویژگی کلاینت (`feature/…`) | وضعیت |
|---|---|---|
| auth (login, otp, session, devices, impersonate) | `auth`, `account` | خالی |
| users (+relations) | `users` | UI موجود |
| courses, scheduling, sessions | `education` | UI موجود |
| attendance | `attendance` (+ صف آفلاین در `core/sync/queue`) | خالی |
| scoring | `scoring` | خالی |
| exams | `exams` | خالی |
| grading | `grading` | خالی |
| live | `live` | خالی |
| recordings | `recordings` | خالی |
| finance | `finance` | خالی (فقط آنلاین) |
| payroll | `payroll` | خالی (فقط آنلاین) |
| messaging, announcements, ads, sms, notifications | `comms` | UI موجود |
| calendar | `calendar` | خالی |
| reports, overview | `reports`, `dashboard` | UI موجود |
| rbac, audit, security | `security` | UI موجود |
| settings | `settings` | UI موجود |
| appmeta (`/v1/app/config`, 426) | `appupdate` | خالی |
| datasync | `core/sync` | خالی |
| jobs | — (فقط سرور) | — |

قرارداد API: `GET /v1/openapi.json` را در `api/openapi.json` بگذارید و DTOها را زیر `core/network/dto` یا `feature/<x>/data/remote` تولید کنید.
