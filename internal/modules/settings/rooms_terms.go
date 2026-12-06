package settings

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// ListRooms returns all rooms ordered by name.
func (s *Service) ListRooms(ctx context.Context) ([]domain.Room, error) {
	return s.rooms.Find(ctx, bson.M{}, mongox.FindOpts{Sort: bson.D{{Key: "name", Value: 1}}})
}

// GetRoom returns one room.
func (s *Service) GetRoom(ctx context.Context, id string) (*domain.Room, error) {
	return s.rooms.Get(ctx, id)
}

// CreateRoom validates and stores a new room.
func (s *Service) CreateRoom(ctx context.Context, r *domain.Room, by string) error {
	if r.Name == "" || r.Capacity < 0 {
		return apperr.Validation("room name is required and capacity cannot be negative")
	}
	r.Active, r.CreatedBy = true, by
	return s.rooms.Insert(ctx, r)
}

// UpdateRoom applies a partial update to a room.
func (s *Service) UpdateRoom(ctx context.Context, id string, set bson.M) error {
	return s.rooms.Update(ctx, id, set)
}

// DeleteRoom soft-deletes a room.
func (s *Service) DeleteRoom(ctx context.Context, id string) error {
	return s.rooms.SoftDelete(ctx, id)
}

// ListTerms returns all terms, newest first.
func (s *Service) ListTerms(ctx context.Context) ([]domain.Term, error) {
	return s.terms.Find(ctx, bson.M{}, mongox.FindOpts{Sort: bson.D{{Key: "startsAt", Value: -1}}})
}

// CurrentTerm returns the term flagged as current, or nil.
func (s *Service) CurrentTerm(ctx context.Context) (*domain.Term, error) {
	return s.terms.FindOneOrNil(ctx, bson.M{"current": true})
}

// CreateTerm validates and stores a term; making it current clears the flag elsewhere.
func (s *Service) CreateTerm(ctx context.Context, t *domain.Term, by string) error {
	if t.Name == "" || !t.EndsAt.After(t.StartsAt) {
		return apperr.Validation("term name is required and endsAt must be after startsAt")
	}
	t.CreatedBy = by
	if err := s.terms.Insert(ctx, t); err != nil {
		return err
	}
	if t.Current {
		return s.makeCurrent(ctx, t.ID)
	}
	return nil
}

// UpdateTerm applies a partial update; "current" is handled exclusively.
func (s *Service) UpdateTerm(ctx context.Context, id string, set bson.M) error {
	if err := s.terms.Update(ctx, id, set); err != nil {
		return err
	}
	if v, ok := set["current"].(bool); ok && v {
		return s.makeCurrent(ctx, id)
	}
	return nil
}

// makeCurrent flags one term as current and clears the others.
func (s *Service) makeCurrent(ctx context.Context, id string) error {
	_, err := s.terms.Raw(ctx, bson.M{"_id": bson.M{"$ne": id}, "current": true}, bson.M{"$set": bson.M{"current": false}}, true)
	return err
}

// DeleteTerm soft-deletes a term.
func (s *Service) DeleteTerm(ctx context.Context, id string) error {
	return s.terms.SoftDelete(ctx, id)
}
