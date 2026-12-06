package scoring

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// defaultRules are the agreed default automatic scoring rules.
func defaultRules() []domain.ScoringRule {
	return []domain.ScoringRule{
		{Key: domain.RulePresent, Name: "Present (incl. grace period)", Points: 2, Enabled: true},
		{Key: domain.RuleLate, Name: "Late (after grace period)", Points: -1, Enabled: true},
		{Key: domain.RuleAbsent, Name: "Absent without notice", Points: -3, Enabled: true},
		{Key: domain.RuleAbsentExcused, Name: "Absent with prior notice", Points: 0, Enabled: true},
		{Key: domain.RuleStreak5, Name: "Every 5 consecutive on-time sessions", Points: 5, Enabled: true},
		{Key: domain.RuleFullWeek, Name: "Perfect attendance for a whole week", Points: 3, Enabled: true},
		{Key: domain.RuleAssignmentDone, Name: "Assignment done", Points: 2, Enabled: true},
		{Key: domain.RuleAssignmentMiss, Name: "Assignment missing", Points: -2, Enabled: true},
	}
}

// SeedRules creates the default rules that do not exist yet.
func (s *Service) SeedRules(ctx context.Context) error {
	for _, r := range defaultRules() {
		cur, err := s.rules.FindOneOrNil(ctx, bson.M{"key": r.Key})
		if err != nil {
			return err
		}
		if cur == nil {
			if err := s.rules.Insert(ctx, &r); err != nil {
				return err
			}
		}
	}
	return nil
}

// ListRules returns all scoring rules.
func (s *Service) ListRules(ctx context.Context) ([]domain.ScoringRule, error) {
	return s.rules.Find(ctx, bson.M{}, mongox.FindOpts{Sort: bson.D{{Key: "key", Value: 1}}})
}

// UpdateRule changes a rule's name, points or enabled flag.
func (s *Service) UpdateRule(ctx context.Context, key string, name *string, points *int, enabled *bool) (*domain.ScoringRule, error) {
	r, err := s.rules.FindOne(ctx, bson.M{"key": key})
	if err != nil {
		return nil, err
	}
	set := bson.M{}
	if name != nil {
		set["name"] = *name
	}
	if points != nil {
		if *points < -1000 || *points > 1000 {
			return nil, apperr.Validation("points must be between -1000 and 1000")
		}
		set["points"] = *points
	}
	if enabled != nil {
		set["enabled"] = *enabled
	}
	if len(set) == 0 {
		return nil, apperr.BadRequest("no fields to update")
	}
	if err := s.rules.Update(ctx, r.ID, set); err != nil {
		return nil, err
	}
	return s.rules.Get(ctx, r.ID)
}

// rulePoints returns the points of an enabled rule (ok=false when missing/disabled).
func (s *Service) rulePoints(ctx context.Context, key string) (int, bool) {
	r, err := s.rules.FindOneOrNil(ctx, bson.M{"key": key, "enabled": true})
	if err != nil || r == nil {
		return 0, false
	}
	return r.Points, true
}

// EventInput is the payload to create or update a score event.
type EventInput struct {
	Name       string  `json:"name"`
	Multiplier float64 `json:"multiplier"`
	From       string  `json:"from"` // RFC3339
	To         string  `json:"to"`
	CourseID   string  `json:"courseId"`
	AppliesTo  string  `json:"appliesTo"`
}
