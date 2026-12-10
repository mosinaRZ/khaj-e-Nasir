package payroll

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// maxLineAmount bounds the absolute amount of any single payroll line (rials).
const maxLineAmount int64 = 100_000_000_000

// decidable reports why a line may not be decided (again). Rejected and edited
// lines are final, and the adjustment line that an edit creates is managed
// together with its original; only a line flagged for review (its session
// changed after computing) can be decided once more.
func decidable(l domain.PayrollLine) error {
	switch {
	case l.AdjustsLineID != "":
		return apperr.Conflict("an adjustment line is managed through the line it adjusts").WithCode("line_locked")
	case (l.Decision == domain.DecRejected || l.Decision == domain.DecEdited) && !l.NeedsReview:
		return apperr.Conflict("a rejected or edited line is final").WithCode("line_locked")
	}
	return nil
}

// targetLines resolves the lines a decision applies to (all pending when none
// given). Every requested ID must exist in the run.
func (s *Service) targetLines(ctx context.Context, runID string, in DecideInput) ([]domain.PayrollLine, error) {
	q := bson.M{"runId": runID}
	want := map[string]bool{}
	if len(in.LineIDs) > 0 {
		for _, id := range in.LineIDs {
			want[id] = true
		}
		ids := make([]string, 0, len(want))
		for id := range want {
			ids = append(ids, id)
		}
		q["_id"] = bson.M{"$in": ids}
	} else {
		q["decision"] = domain.DecPending
	}
	list, err := s.lines.Find(ctx, q, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	if len(list) == 0 || (len(want) > 0 && len(list) != len(want)) {
		return nil, apperr.NotFound("lines")
	}
	return list, nil
}

// setDecision records a decision on lines; nothing is changed unless every
// line may be decided.
func (s *Service) setDecision(ctx context.Context, lines []domain.PayrollLine, decision, note, by string) error {
	for _, l := range lines {
		if err := decidable(l); err != nil {
			return err
		}
	}
	for _, l := range lines {
		set := bson.M{"decision": decision, "decidedBy": by, "decisionNote": note, "needsReview": false}
		if err := s.lines.Update(ctx, l.ID, set); err != nil {
			return err
		}
	}
	return nil
}

// checkEditAmount validates the new effective amount of an edited line: it is
// bounded, a payment line cannot turn negative and a deduction cannot turn
// into a payment.
func checkEditAmount(orig domain.PayrollLine, newAmount int64) error {
	if newAmount > maxLineAmount || newAmount < -maxLineAmount {
		return apperr.Validation("newAmount is out of range")
	}
	deduction := orig.Kind == domain.LineDeduction || orig.Amount < 0
	if deduction && newAmount > 0 {
		return apperr.Validation("a deduction cannot become a positive amount")
	}
	if !deduction && newAmount < 0 {
		return apperr.Validation("a payment line cannot become negative; add a deduction instead")
	}
	return nil
}

// editLine changes one line's effective amount via an adjustment line.
func (s *Service) editLine(ctx context.Context, runID string, lines []domain.PayrollLine, newAmount *int64, note, by string) error {
	if len(lines) != 1 || newAmount == nil || note == "" {
		return apperr.Validation("edit needs exactly one line, newAmount and a note")
	}
	orig := lines[0]
	if err := decidable(orig); err != nil {
		return err
	}
	if err := checkEditAmount(orig, *newAmount); err != nil {
		return err
	}
	adj := &domain.PayrollLine{RunID: runID, StaffID: orig.StaffID, Kind: domain.LineAdjustment, SessionID: orig.SessionID,
		Amount: *newAmount - orig.Amount, Percent: 100, Reason: "head edit: " + note, AdjustsLineID: orig.ID,
		Decision: domain.DecApproved, DecidedBy: by, DecisionNote: note}
	adj.CreatedBy = by
	if err := s.lines.Insert(ctx, adj); err != nil {
		return err
	}
	return s.lines.Update(ctx, orig.ID, bson.M{"decision": domain.DecEdited, "decidedBy": by, "decisionNote": note, "needsReview": false})
}
