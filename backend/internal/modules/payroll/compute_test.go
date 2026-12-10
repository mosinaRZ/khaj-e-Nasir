package payroll

import (
	"testing"
	"time"

	"khajenasir-man/internal/domain"
)

// session builds a one-hour test session with the given status.
func session(id, status string, num int) domain.Session {
	start := time.Date(2026, 12, 1, 12, 0, 0, 0, time.UTC)
	return domain.Session{Base: baseWithID(id), Number: num, StartsAt: start, EndsAt: start.Add(time.Hour), Status: status}
}

// TestComputeHourly verifies outcome percentages and rounding.
func TestComputeHourly(t *testing.T) {
	c := domain.StaffContract{StaffID: "t1", Type: domain.ContractHourly, HourlyRate: 1_000_000, Percents: domain.DefaultPercents()}
	lines := ComputeLines(c, []domain.Session{
		session("a", domain.SessionHeld, 1),
		session("b", domain.SessionSuspended, 2),
		session("c", domain.SessionPlanned, 3),
	}, nil)
	if len(lines) != 3 {
		t.Fatalf("expected 3 lines, got %d", len(lines))
	}
	if lines[0].Amount != 1_000_000 {
		t.Errorf("held hour should pay the full rate, got %d", lines[0].Amount)
	}
	if lines[1].Amount != 0 || lines[1].Percent != 0 {
		t.Errorf("suspended should pay 0, got %+v", lines[1])
	}
	if !lines[2].NeedsReview {
		t.Error("an unresolved session must be flagged for review")
	}
}

// TestMakeupNotPaidTwice verifies the makeup rule when the original was paid.
func TestMakeupNotPaidTwice(t *testing.T) {
	p := domain.DefaultPercents()
	p[domain.OutcomeSuspended] = 100 // e.g. institute holiday paid in full
	c := domain.StaffContract{StaffID: "t1", Type: domain.ContractPerSession, PerSessionRate: 500_000, Percents: p}
	orig := session("o", domain.SessionSuspended, 4)
	mk := session("m", domain.SessionHeld, 4)
	mk.IsMakeup, mk.MakeupOf = true, "o"
	lines := ComputeLines(c, []domain.Session{mk}, map[string]domain.Session{"o": orig})
	if lines[0].Amount != 0 {
		t.Errorf("makeup of a paid session must pay 0, got %d", lines[0].Amount)
	}
}

// TestMonthlyWithDeduction verifies base salary and the unannounced-absence deduction.
func TestMonthlyWithDeduction(t *testing.T) {
	c := domain.StaffContract{StaffID: "t1", Type: domain.ContractMonthly, MonthlyBase: 20_000_000, NotHeldDeduction: 300_000, Percents: domain.DefaultPercents()}
	s := session("x", domain.SessionNotHeld, 5)
	s.Fault = domain.FaultTeacher
	lines := ComputeLines(c, []domain.Session{s}, nil)
	for i := range lines {
		lines[i].Decision = domain.DecApproved
	}
	gross, ded := Totals(lines)
	if gross != 20_000_000 || ded != 300_000 {
		t.Errorf("gross=%d deductions=%d", gross, ded)
	}
}
