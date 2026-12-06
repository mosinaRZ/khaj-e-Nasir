// Package finance records (does not process) money: tuition fees and
// installments, received payments with receipt numbers, expenses and an
// append-only ledger. There is no payment gateway. Corrections are made with
// reversal entries, never by editing or deleting.
package finance

import (
	"context"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/mongox"
)

// Directory reads users (implemented by users).
type Directory interface {
	Get(ctx context.Context, id string) (*domain.User, error)
	DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
}

// Service implements financial recording and reporting.
type Service struct {
	client   *mongox.Client
	fees     *mongox.Store[domain.Fee]
	insts    *mongox.Store[domain.Installment]
	payments *mongox.Store[domain.PaymentRecord]
	expenses *mongox.Store[domain.Expense]
	ledger   *mongox.Store[domain.LedgerEntry]
	dir      Directory
}

// NewService creates the finance service.
func NewService(c *mongox.Client, dir Directory) *Service {
	return &Service{
		client:   c,
		fees:     mongox.NewStore[domain.Fee](c.DB, domain.ColFees),
		insts:    mongox.NewStore[domain.Installment](c.DB, domain.ColInstallments),
		payments: mongox.NewStore[domain.PaymentRecord](c.DB, domain.ColPayments),
		expenses: mongox.NewStore[domain.Expense](c.DB, domain.ColExpenses),
		ledger:   mongox.NewStore[domain.LedgerEntry](c.DB, domain.ColLedger),
		dir:      dir,
	}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.fees.Col(), mongox.Unique("courseId", "studentId"), mongox.Idx("studentId")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.insts.Col(), mongox.Idx("feeId", "seq"), mongox.Idx("dueDate")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.payments.Col(), mongox.Unique("receiptNo"), mongox.UniqueString("reversalOf"),
		mongox.Idx("studentId", "-paidAt"), mongox.Idx("feeId")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.expenses.Col(), mongox.UniqueString("reversalOf"), mongox.Idx("-spentAt")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.ledger.Col(), mongox.Idx("kind", "-at"), mongox.Idx("studentId", "-at"), mongox.Idx("staffId", "-at"))
}

// addLedger appends an immutable ledger line (call inside a transaction when
// it must be atomic with the record it describes).
func (s *Service) addLedger(ctx context.Context, kind, dir string, amount int64, refType, refID, studentID, staffID string, at time.Time, memo string) error {
	if at.IsZero() {
		at = timex.Now()
	}
	e := &domain.LedgerEntry{Kind: kind, Direction: dir, Amount: amount, RefType: refType, RefID: refID,
		StudentID: studentID, StaffID: staffID, At: at, Memo: memo}
	e.CreatedBy = "system"
	return s.ledger.Insert(ctx, e)
}

// RecordPayrollLedger writes the cash-out line of a finalized payslip
// (used by the payroll module).
func (s *Service) RecordPayrollLedger(ctx context.Context, staffID, payslipID string, amount int64, at time.Time, memo string) error {
	return s.addLedger(ctx, domain.LedgerPayroll, domain.DirOut, amount, "payslip", payslipID, "", staffID, at, memo)
}
