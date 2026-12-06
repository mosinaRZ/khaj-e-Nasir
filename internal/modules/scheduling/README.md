# scheduling

Overlap detection used by `courses`, `sessions` and `exams`.

| Check | Severity |
|---|---|
| Room double-booking (sessions and in-person exams) | **blocking** unless the caller has `courses.conflict.override` |
| Teacher double-booking | **blocking** (same override) |
| Student overlap with another enrolled course | **warning** (caller may confirm with `force`/`confirm`) |

Cancelled and suspended sessions free their slot. Overlap rule: `startsAt < otherEnd && endsAt > otherStart`.
Holidays are not conflicts: sessions on holidays get `holidayTitle` and are only *suggested* for suspension.
