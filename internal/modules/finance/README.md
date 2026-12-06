# finance

Recording and reporting of money. **No payment gateway**: payments are entered by authorized staff (`finance.payments.record`) and only numbers are viewed.

- Amounts are `int64` **rials**. Collections: `fees`, `installments`, `payments`, `expenses`, `ledger_entries`, `counters` (receipt numbers `R-000001`).
- **Append-only**: payments and expenses are never edited or deleted. A mistake is corrected by a **reversal** record with a negative amount (`reversalOf`, unique, so it can only be reversed once); both lines appear in the ledger. A fee can be replaced only while it has no payments.
- Every payment/expense and its ledger line are written in one **transaction** (needs the MongoDB replica set from `deploy/`). Overpaying a fee is rejected.
- **Students/guardians** see their own fees, installments (paid / partial / overdue / upcoming, allocated oldest-first), payments and printable receipts. Finance staff (`finance.payments.view` org) see everyone.
- **Dashboard** (`finance.dashboard.view`): income, expenses, payroll, net, per-Jalali-month series, receivables, overdue and due-in-30-days amounts. `GET /v1/finance/overdue` lists installments.
- Payroll writes its cash-out through `RecordPayrollLedger`.
- Receipts are returned as printable HTML (RTL, Persian digits); the client prints to PDF.
