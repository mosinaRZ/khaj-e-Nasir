package scoring

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// GiveInput is a manual points request.
type GiveInput struct {
	StudentID string `json:"studentId"`
	Points    int    `json:"points"`
	Reason    string `json:"reason"`
	CourseID  string `json:"courseId"`
}

// Give records manual positive or negative points (no ceiling or floor).
// Negative points require a reason. Active multiplier events apply.
func (s *Service) Give(ctx context.Context, in GiveInput, by string) (*domain.ScoreEntry, error) {
	if in.Points == 0 || in.Points < -1000 || in.Points > 1000 {
		return nil, apperr.Validation("points must be non-zero and between -1000 and 1000")
	}
	if in.Points < 0 && strings.TrimSpace(in.Reason) == "" {
		return nil, apperr.Validation("a reason is required for negative points")
	}
	st, err := s.dir.Get(ctx, in.StudentID)
	if err != nil {
		return nil, err
	}
	if st.Kind != domain.KindStudent {
		return nil, apperr.Validation("points can only be given to students")
	}
	mult, evID := s.multiplierFor(ctx, in.Points, in.CourseID, timex.Now())
	e := &domain.ScoreEntry{StudentID: in.StudentID, Points: applyMultiplier(in.Points, mult), Source: domain.ScoreManual,
		Reason: strings.TrimSpace(in.Reason), GivenBy: by, CourseID: in.CourseID, Multiplier: mult, EventID: evID}
	e.CreatedBy = by
	if err := s.entries.Insert(ctx, e); err != nil {
		return nil, err
	}
	return e, nil
}

// Get returns one ledger entry.
func (s *Service) Get(ctx context.Context, id string) (*domain.ScoreEntry, error) {
	return s.entries.Get(ctx, id)
}

// Reverse neutralises an entry by appending its negation (never edits or deletes).
func (s *Service) Reverse(ctx context.Context, id, reason, by string) (*domain.ScoreEntry, error) {
	orig, err := s.entries.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if orig.ReversalOf != "" {
		return nil, apperr.Conflict("a reversal entry cannot be reversed")
	}
	rev := &domain.ScoreEntry{StudentID: orig.StudentID, Points: -orig.Points, Source: orig.Source, RuleKey: orig.RuleKey,
		Reason: "reversal: " + strings.TrimSpace(reason), GivenBy: by, CourseID: orig.CourseID, SessionID: orig.SessionID,
		Multiplier: orig.Multiplier, ReversalOf: orig.ID}
	rev.CreatedBy = by
	if orig.RefKey != "" {
		rev.RefKey = orig.RefKey + ":rev"
	}
	if err := s.entries.Insert(ctx, rev); err != nil {
		if apperr.Is(err, "duplicate") {
			return nil, apperr.Conflict("the entry was already reversed")
		}
		return nil, err
	}
	return rev, nil
}

// ListForStudent returns a student's ledger entries, newest first.
func (s *Service) ListForStudent(ctx context.Context, studentID, courseID string, limit int) ([]domain.ScoreEntry, error) {
	q := bson.M{"studentId": studentID}
	if courseID != "" {
		q["courseId"] = courseID
	}
	return s.entries.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}, Limit: int64(limit)})
}
