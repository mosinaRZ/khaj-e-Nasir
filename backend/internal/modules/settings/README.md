# settings

Organisation setup data.

| Collection | Content |
|---|---|
| `rooms` | Physical rooms (name, capacity, features, active) |
| `terms` | Academic terms; exactly one can be `current` |
| `holidays` | Official/custom holidays (Gregorian `date` + derived Jalali) |
| `settings` | Singleton (`_id: "app"`): late grace (15 min), max devices (3), edit window, bulk SMS approval, recording retention (7 days), exam reminder defaults, app version gate |

Endpoints: CRUD for rooms/terms/holidays, `POST /v1/holidays/import` (accepts the seed file `iran-official-holidays-1405-1406.json` format), `GET/PUT /v1/settings`.

Other modules use `Service.App(ctx)` (cached 30 s), `HolidayOn(ctx, "YYYY-MM-DD")` and `ValidateReminders`.
Holidays never auto-suspend sessions; they only flag sessions as "suspension suggested".
