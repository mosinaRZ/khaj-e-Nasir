package finance

import (
	"testing"
	"time"

	"khajenasir-man/internal/domain"
)

// TestAllocateInstallments checks FIFO allocation and state derivation.
func TestAllocateInstallments(t *testing.T) {
	now := time.Date(2026, 12, 1, 0, 0, 0, 0, time.UTC)
	inst := []domain.Installment{
		{Seq: 2, Amount: 100, DueDate: now.AddDate(0, 1, 0)},
		{Seq: 1, Amount: 100, DueDate: now.AddDate(0, -1, 0)},
	}
	got := AllocateInstallments(inst, 150, now)
	if got[0].Seq != 1 || got[0].Status != InstPaid || got[0].Paid != 100 {
		t.Errorf("first installment: %+v", got[0])
	}
	if got[1].Status != InstPartial || got[1].Paid != 50 {
		t.Errorf("second installment: %+v", got[1])
	}
	over := AllocateInstallments([]domain.Installment{{Seq: 1, Amount: 100, DueDate: now.AddDate(0, -1, 0)}}, 0, now)
	if over[0].Status != InstOverdue {
		t.Errorf("expected overdue, got %s", over[0].Status)
	}
}
