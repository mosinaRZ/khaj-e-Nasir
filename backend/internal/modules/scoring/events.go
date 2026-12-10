package scoring

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// ListEvents returns all score events, newest first.
func (s *Service) ListEvents(ctx context.Context) ([]domain.ScoreEvent, error) {
	return s.events.Find(ctx, bson.M{}, mongox.FindOpts{Sort: bson.D{{Key: "from", Value: -1}}})
}

// CreateEvent validates and stores a multiplier event.
func (s *Service) CreateEvent(ctx context.Context, name string, mult float64, from, to time.Time, courseID, appliesTo, by string) (*domain.ScoreEvent, error) {
	if name == "" || mult <= 0 || mult > 10 || !to.After(from) {
		return nil, apperr.Validation("name, a multiplier in (0, 10] and a valid from/to range are required")
	}
	if appliesTo != "positive" && appliesTo != "all" {
		appliesTo = "positive"
	}
	e := &domain.ScoreEvent{Name: name, Multiplier: mult, From: from.UTC(), To: to.UTC(), CourseID: courseID, AppliesTo: appliesTo, Active: true}
	e.CreatedBy = by
	if err := s.events.Insert(ctx, e); err != nil {
		return nil, err
	}
	return e, nil
}

// UpdateEvent applies a partial update to an event.
func (s *Service) UpdateEvent(ctx context.Context, id string, set bson.M) error {
	return s.events.Update(ctx, id, set)
}

// DeleteEvent soft-deletes an event (already applied multipliers are kept in the ledger).
func (s *Service) DeleteEvent(ctx context.Context, id string) error {
	return s.events.SoftDelete(ctx, id)
}
