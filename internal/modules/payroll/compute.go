// Package payroll implements staff contracts and the monthly payroll
// workflow: the system proposes lines per session outcome, an accountant may
// review, and the head approves, rejects or edits (edits create adjustment
// lines; originals are never overwritten). Finalizing creates immutable
// payslips and ledger entries. Amounts are int64 rials.
package payroll

import (
	"fmt"
	"time"

	"khajenasir-man/internal/domain"
)

// percentFor returns the payment percentage of an outcome (contract value or default).
func percentFor(c domain.StaffContract, outcome string) int {
	if v, ok := c.Percents[outcome]; ok {
		return v
	}
	return domain.DefaultPercents()[outcome]
}

// mulDiv returns round(a*b/d) for non-negative operands (half up).
func mulDiv(a, b, d int64) int64 { return (a*b + d/2) / d }

// outcomeOf maps a session to its payroll outcome; resolved is false for
// sessions that are still planned or in progress.
func outcomeOf(s domain.Session) (outcome string, resolved bool) {
	switch s.Status {
	case domain.SessionHeld:
		if s.IsMakeup {
			return domain.OutcomeMakeupHeld, true
		}
		return domain.OutcomeHeld, true
	case domain.SessionSuspended:
		return domain.OutcomeSuspended, true
	case domain.SessionCancelled:
		return domain.OutcomeCancelled, true
	case domain.SessionNotHeld:
		if s.Fault == domain.FaultInstitute {
			return domain.OutcomeNotHeldInstitute, true
		}
		return domain.OutcomeNotHeldTeacher, true
	}
	return "", false
}

// sessionAmount computes the pay of one session for a contract and percentage.
func sessionAmount(c domain.StaffContract, s domain.Session, percent int) int64 {
	switch c.Type {
	case domain.ContractHourly:
		minutes := int64(s.EndsAt.Sub(s.StartsAt) / time.Minute)
		return mulDiv(c.HourlyRate*minutes, int64(percent), 60*100)
	case domain.ContractPerSession, domain.ContractMixed:
		return mulDiv(c.PerSessionRate, int64(percent), 100)
	}
	return 0
}

// ComputeLines proposes the payroll lines of one staff member for the given
// sessions (those taught in the month). originals holds the sessions that
// makeups replace, so a makeup is not paid twice.
func ComputeLines(c domain.StaffContract, sessions []domain.Session, originals map[string]domain.Session) []domain.PayrollLine {
	var lines []domain.PayrollLine
	if c.Type == domain.ContractMonthly || c.Type == domain.ContractMixed {
		lines = append(lines, newLine(c.StaffID, domain.LineBase, "", c.MonthlyBase, 100, "monthly base salary"))
	}
	for _, s := range sessions {
		outcome, resolved := outcomeOf(s)
		if !resolved {
			l := newLine(c.StaffID, domain.LineSession, s.ID, 0, 0, fmt.Sprintf("session #%d is still %s", s.Number, s.Status))
			l.SessionStatus, l.NeedsReview = s.Status, true
			lines = append(lines, l)
			continue
		}
		percent, reason := percentFor(c, outcome), fmt.Sprintf("session #%d: %s", s.Number, outcome)
		if outcome == domain.OutcomeMakeupHeld {
			if orig, ok := originals[s.MakeupOf]; ok {
				if o, res := outcomeOf(orig); res && percentFor(c, o) > 0 {
					percent, reason = 0, fmt.Sprintf("session #%d: makeup of a session that was already paid", s.Number)
				}
			}
		}
		l := newLine(c.StaffID, domain.LineSession, s.ID, sessionAmount(c, s, percent), percent, reason)
		l.SessionStatus, l.Outcome = s.Status, outcome
		lines = append(lines, l)
		if outcome == domain.OutcomeNotHeldTeacher && c.NotHeldDeduction > 0 {
			d := newLine(c.StaffID, domain.LineDeduction, s.ID, -c.NotHeldDeduction, 100, fmt.Sprintf("deduction: session #%d was not held without notice", s.Number))
			d.Outcome = outcome
			lines = append(lines, d)
		}
	}
	return lines
}

// newLine builds a pending proposal line.
func newLine(staffID, kind, sessionID string, amount int64, percent int, reason string) domain.PayrollLine {
	return domain.PayrollLine{StaffID: staffID, Kind: kind, SessionID: sessionID, Amount: amount, Percent: percent,
		Reason: reason, Decision: domain.DecPending}
}

// Totals sums the effective lines of a staff member: approved and edited
// originals plus approved adjustments (rejected and pending lines excluded).
func Totals(lines []domain.PayrollLine) (gross, deductions int64) {
	for _, l := range lines {
		if l.Decision != domain.DecApproved && l.Decision != domain.DecEdited {
			continue
		}
		if l.Amount >= 0 {
			gross += l.Amount
		} else {
			deductions += -l.Amount
		}
	}
	return gross, deductions
}
