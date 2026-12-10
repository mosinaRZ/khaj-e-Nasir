package payroll

import (
	"context"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/mongox"
)

// Directory reads users (implemented by users).
type Directory interface {
	Get(ctx context.Context, id string) (*domain.User, error)
	DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
}

// LedgerWriter records payroll cash-out in the ledger (implemented by finance).
type LedgerWriter interface {
	RecordPayrollLedger(ctx context.Context, staffID, payslipID string, amount int64, at time.Time, memo string) error
}

// Service implements contracts, payroll runs and payslips.
type Service struct {
	client    *mongox.Client
	contracts *mongox.Store[domain.StaffContract]
	runs      *mongox.Store[domain.PayrollRun]
	lines     *mongox.Store[domain.PayrollLine]
	payslips  *mongox.Store[domain.Payslip]
	sessions  *mongox.Store[domain.Session]
	dir       Directory
	ledger    LedgerWriter
}

// NewService creates the payroll service.
func NewService(c *mongox.Client, dir Directory, ledger LedgerWriter) *Service {
	return &Service{
		client:    c,
		contracts: mongox.NewStore[domain.StaffContract](c.DB, domain.ColContracts),
		runs:      mongox.NewStore[domain.PayrollRun](c.DB, domain.ColPayrollRuns),
		lines:     mongox.NewStore[domain.PayrollLine](c.DB, domain.ColPayrollLines),
		payslips:  mongox.NewStore[domain.Payslip](c.DB, domain.ColPayslips),
		sessions:  mongox.NewStore[domain.Session](c.DB, domain.ColSessions),
		dir:       dir, ledger: ledger,
	}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.contracts.Col(), mongox.Idx("staffId", "active")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.runs.Col(), mongox.Unique("year", "month")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.lines.Col(), mongox.Idx("runId", "staffId"), mongox.Idx("sessionId")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.payslips.Col(), mongox.Unique("runId", "staffId"), mongox.Idx("staffId", "-year", "-month"), mongox.Unique("number"))
}
