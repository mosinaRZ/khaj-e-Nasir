package payroll

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/mongox"
)

// DecideInput is the head's decision on payroll lines.
type DecideInput struct {
	Action    string   `json:"action"` // approve | reject | edit
	LineIDs   []string `json:"lineIds"`
	NewAmount *int64   `json:"newAmount"`
	Note      string   `json:"note"`
}

// Submit moves a draft run to review (an accountant can then comment).
func (s *Service) Submit(ctx context.Context, runID string) (*domain.PayrollRun, error) {
	if _, err := s.mustOpen(ctx, runID, domain.RunDraft); err != nil {
		return nil, err
	}
	n, err := s.lines.Count(ctx, bson.M{"runId": runID})
	if err != nil {
		return nil, err
	}
	if n == 0 {
		return nil, apperr.Conflict("the run has no lines (create contracts first)")
	}
	if err := s.runs.Update(ctx, runID, bson.M{"status": domain.RunInReview}); err != nil {
		return nil, err
	}
	return s.runs.Get(ctx, runID)
}

// Comment stores a reviewer's remark on a line (it does not decide anything).
func (s *Service) Comment(ctx context.Context, runID, lineID, comment string) error {
	if _, err := s.mustOpen(ctx, runID, domain.RunDraft, domain.RunInReview); err != nil {
		return err
	}
	l, err := s.lineOf(ctx, runID, lineID)
	if err != nil {
		return err
	}
	return s.lines.Update(ctx, l.ID, bson.M{"reviewComment": strings.TrimSpace(comment)})
}

// lineOf loads a line and checks it belongs to the run.
func (s *Service) lineOf(ctx context.Context, runID, lineID string) (*domain.PayrollLine, error) {
	l, err := s.lines.Get(ctx, lineID)
	if err != nil {
		return nil, err
	}
	if l.RunID != runID {
		return nil, apperr.NotFound("line")
	}
	return l, nil
}

// Decide applies the head's approve / reject / edit decision. Editing never
// overwrites the proposal: it adds an adjustment line with the difference.
func (s *Service) Decide(ctx context.Context, runID string, in DecideInput, by string) (*RunView, error) {
	if _, err := s.mustOpen(ctx, runID, domain.RunDraft, domain.RunInReview); err != nil {
		return nil, err
	}
	targets, err := s.targetLines(ctx, runID, in)
	if err != nil {
		return nil, err
	}
	note := strings.TrimSpace(in.Note)
	switch in.Action {
	case "approve":
		err = s.setDecision(ctx, targets, domain.DecApproved, note, by)
	case "reject":
		if note == "" {
			return nil, apperr.Validation("a note is required when rejecting lines")
		}
		err = s.setDecision(ctx, targets, domain.DecRejected, note, by)
	case "edit":
		err = s.editLine(ctx, runID, targets, in.NewAmount, note, by)
	default:
		return nil, apperr.Validation("action must be approve, reject or edit")
	}
	if err != nil {
		return nil, err
	}
	return s.View(ctx, runID)
}

// targetLines resolves the lines a decision applies to (all pending when none given).
func (s *Service) targetLines(ctx context.Context, runID string, in DecideInput) ([]domain.PayrollLine, error) {
	q := bson.M{"runId": runID}
	if len(in.LineIDs) > 0 {
		q["_id"] = bson.M{"$in": in.LineIDs}
	} else {
		q["decision"] = domain.DecPending
	}
	list, err := s.lines.Find(ctx, q, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	if len(list) == 0 {
		return nil, apperr.NotFound("lines")
	}
	return list, nil
}

// setDecision records a decision on lines.
func (s *Service) setDecision(ctx context.Context, lines []domain.PayrollLine, decision, note, by string) error {
	for _, l := range lines {
		set := bson.M{"decision": decision, "decidedBy": by, "decisionNote": note, "needsReview": false}
		if err := s.lines.Update(ctx, l.ID, set); err != nil {
			return err
		}
	}
	return nil
}

// editLine changes one line's effective amount via an adjustment line.
func (s *Service) editLine(ctx context.Context, runID string, lines []domain.PayrollLine, newAmount *int64, note, by string) error {
	if len(lines) != 1 || newAmount == nil || note == "" {
		return apperr.Validation("edit needs exactly one line, newAmount and a note")
	}
	orig := lines[0]
	if orig.Decision == domain.DecRejected || orig.AdjustsLineID != "" {
		return apperr.Conflict("this line cannot be edited")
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

// RejectRun returns the whole run to draft with an explanation.
func (s *Service) RejectRun(ctx context.Context, runID, note, by string) (*domain.PayrollRun, error) {
	if strings.TrimSpace(note) == "" {
		return nil, apperr.Validation("a note is required")
	}
	if _, err := s.mustOpen(ctx, runID, domain.RunInReview, domain.RunApproved); err != nil {
		return nil, err
	}
	if err := s.runs.Update(ctx, runID, bson.M{"status": domain.RunDraft, "note": strings.TrimSpace(note), "decidedBy": by}); err != nil {
		return nil, err
	}
	return s.runs.Get(ctx, runID)
}

// ApproveRun approves a run once every line has been decided.
func (s *Service) ApproveRun(ctx context.Context, runID, by string) (*domain.PayrollRun, error) {
	if _, err := s.mustOpen(ctx, runID, domain.RunDraft, domain.RunInReview); err != nil {
		return nil, err
	}
	pending, err := s.lines.Count(ctx, bson.M{"runId": runID, "decision": domain.DecPending})
	if err != nil {
		return nil, err
	}
	if pending > 0 {
		return nil, apperr.Conflict("some lines are still pending a decision").WithCode("pending_lines")
	}
	flagged, err := s.lines.Count(ctx, bson.M{"runId": runID, "needsReview": true})
	if err != nil {
		return nil, err
	}
	if flagged > 0 {
		return nil, apperr.Conflict("some lines changed after computing and need review").WithCode("needs_review")
	}
	if err := s.runs.Update(ctx, runID, bson.M{"status": domain.RunApproved, "decidedBy": by}); err != nil {
		return nil, err
	}
	return s.runs.Get(ctx, runID)
}

// AdjustInput adds a manual bonus or deduction to a run.
type AdjustInput struct {
	StaffID string `json:"staffId"`
	Kind    string `json:"kind"` // bonus | deduction
	Amount  int64  `json:"amount"`
	Reason  string `json:"reason"`
}

// AddAdjustment adds a manual bonus/deduction line (pending until the head decides).
func (s *Service) AddAdjustment(ctx context.Context, runID string, in AdjustInput, by string) (*domain.PayrollLine, error) {
	if _, err := s.mustOpen(ctx, runID, domain.RunDraft, domain.RunInReview); err != nil {
		return nil, err
	}
	if in.Amount <= 0 || strings.TrimSpace(in.Reason) == "" || (in.Kind != "bonus" && in.Kind != "deduction") {
		return nil, apperr.Validation("kind (bonus|deduction), a positive amount and a reason are required")
	}
	if _, err := s.dir.Get(ctx, in.StaffID); err != nil {
		return nil, err
	}
	amount, kind := in.Amount, domain.LineAdjustment
	if in.Kind == "deduction" {
		amount, kind = -in.Amount, domain.LineDeduction
	}
	l := &domain.PayrollLine{RunID: runID, StaffID: in.StaffID, Kind: kind, Amount: amount, Percent: 100,
		Reason: strings.TrimSpace(in.Reason), Decision: domain.DecPending}
	l.CreatedBy = by
	if err := s.lines.Insert(ctx, l); err != nil {
		return nil, err
	}
	return l, nil
}

// Subscribe flags lines of non-finalized runs when their session changes.
func (s *Service) Subscribe(bus *events.Bus) {
	bus.Subscribe(events.TopicSessionChanged, func(ctx context.Context, p any) error {
		e, ok := p.(events.SessionChanged)
		if !ok {
			return nil
		}
		open, err := s.runs.Find(ctx, bson.M{"status": bson.M{"$ne": domain.RunFinalized}}, mongox.FindOpts{})
		if err != nil || len(open) == 0 {
			return err
		}
		ids := make([]string, 0, len(open))
		for _, r := range open {
			ids = append(ids, r.ID)
		}
		_, err = s.lines.Raw(ctx, bson.M{"sessionId": e.SessionID, "runId": bson.M{"$in": ids}, "kind": domain.LineSession},
			bson.M{"$set": bson.M{"needsReview": true}}, true)
		return err
	})
}
