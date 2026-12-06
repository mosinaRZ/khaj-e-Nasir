// Package scoring maintains an append-only points ledger per student:
// manual points from teachers, automatic points from attendance and
// assignments, time-boxed multiplier events and the institute leaderboard.
package scoring

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/mongox"
)

// Directory resolves student names (implemented by users).
type Directory interface {
	DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
	ActiveStudentNames(ctx context.Context) (map[string]string, error)
	Get(ctx context.Context, id string) (*domain.User, error)
}

// TermReader returns the current academic term (implemented by settings).
type TermReader interface {
	CurrentTerm(ctx context.Context) (*domain.Term, error)
}

// Service implements the scoring ledger.
type Service struct {
	entries  *mongox.Store[domain.ScoreEntry]
	rules    *mongox.Store[domain.ScoringRule]
	events   *mongox.Store[domain.ScoreEvent]
	sessions *mongox.Store[domain.Session]
	attend   *mongox.Store[domain.Attendance]
	dir      Directory
	terms    TermReader
}

// NewService creates the scoring service.
func NewService(c *mongox.Client, dir Directory, terms TermReader) *Service {
	return &Service{
		entries:  mongox.NewStore[domain.ScoreEntry](c.DB, domain.ColScores),
		rules:    mongox.NewStore[domain.ScoringRule](c.DB, domain.ColScoringRules),
		events:   mongox.NewStore[domain.ScoreEvent](c.DB, domain.ColScoreEvents),
		sessions: mongox.NewStore[domain.Session](c.DB, domain.ColSessions),
		attend:   mongox.NewStore[domain.Attendance](c.DB, domain.ColAttendance),
		dir:      dir, terms: terms,
	}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.entries.Col(), mongox.UniqueString("refKey"), mongox.UniqueString("reversalOf"),
		mongox.Idx("studentId", "-createdAt"), mongox.Idx("courseId", "studentId")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.rules.Col(), mongox.Unique("key")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.events.Col(), mongox.Idx("active", "from", "to"))
}

// multiplierFor returns the best active multiplier for a points value in a
// course at time t, and the event that provides it (1 and "" when none).
func (s *Service) multiplierFor(ctx context.Context, points int, courseID string, t time.Time) (float64, string) {
	evs, err := s.events.Find(ctx, bson.M{"active": true, "from": bson.M{"$lte": t}, "to": bson.M{"$gt": t}}, mongox.FindOpts{})
	if err != nil {
		return 1, ""
	}
	best, id := 1.0, ""
	for _, e := range evs {
		if e.CourseID != "" && e.CourseID != courseID {
			continue
		}
		if points <= 0 && e.AppliesTo != "all" {
			continue
		}
		if e.Multiplier > best {
			best, id = e.Multiplier, e.ID
		}
	}
	return best, id
}

// applyMultiplier scales points by the multiplier, rounding to the nearest integer.
func applyMultiplier(points int, m float64) int {
	v := float64(points) * m
	if v >= 0 {
		return int(v + 0.5)
	}
	return int(v - 0.5)
}
