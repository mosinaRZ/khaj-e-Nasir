# scoring

Append-only points ledger, automatic rules, multiplier events and the leaderboard.

- Collections: `score_entries` (never edited or deleted), `scoring_rules`, `score_events`.
- **Manual points**: teachers/managers give any positive or negative amount (no cap/floor; negative needs a reason). Corrections are **reversal entries** (`reversalOf`), never edits.
- **Automatic points** (rules editable by the head, defaults): on time (incl. grace) +2, late -1, absent -3, excused absence 0, 5 consecutive on-time sessions +5, perfect week +3, assignment done +2, assignment missing -2. Editing attendance reverses the previous automatic entry and appends the new one; bonuses are idempotent via unique `refKey`.
- **Events**: multiplier within a time window (e.g. x2), per institute or course, applied to positive points (or all). The applied multiplier is stored on each entry.
- **Leaderboard**: whole institute, views `all` and `term`; competition ranking; negative totals allowed; shows real names (no pseudonyms). Student summaries show rank and distance from the institute (and course) average.
- Consumes events `attendance.recorded` and `grade.recorded`.

Endpoints: `POST /v1/scores`, `POST /v1/scores/{id}/reverse`, `GET /v1/students/{id}/scores`, `GET /v1/leaderboard`, rules and events CRUD.
