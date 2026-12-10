# payroll

Staff contracts and the monthly payroll workflow (amounts in **rials**, months are **Jalali**).

**Contracts** (`payroll.contracts.manage`): `monthly`, `hourly`, `per_session`, `mixed` (monthly base + per-session). A new version ends the previous active one. Each contract has a percentage per session outcome (defaults): held 100, suspended 0, cancelled 0, not held by teacher 0 (+ optional deduction), not held by institute 100, makeup held 100. A makeup is paid 0 if the session it replaces was already paid (`makeupReplacesOriginal`).

**Workflow**
```
draft --submit--> in_review --approve (head)--> approved --finalize (head)--> finalized
  ^                    |                           |
  +------ reject (head, with a note) --------------+
```
1. `POST /v1/payroll/runs {year, month}` (`payroll.run.compute`) computes proposal lines from session outcomes (`pending`).
2. An accountant (`payroll.run.review`) can comment on lines and add bonuses/deductions (`payroll.adjustments.manage`).
3. The head (`payroll.run.decide`) **approves, rejects or edits** lines. An edit never overwrites the proposal: it adds an *adjustment* line with the difference and marks the original `edited`. Rejected lines are excluded.
4. A run can be approved only when no line is pending or flagged `needsReview` (a session changed after computing).
5. `finalize` creates immutable **payslips** (`P-000001`) and writes the cash-out to the ledger in one transaction. `paid` records the manual payout. Later corrections go into the next run.

Staff see only their own finalized payslips (`payroll.payslips.view`, self scope); printable HTML with Jalali month and Persian digits.
