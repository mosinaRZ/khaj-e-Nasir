package courses

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// PatternInput is the payload to create a schedule pattern.
type PatternInput struct {
	Weekdays   []int  `json:"weekdays"` // 0=Sunday ... 6=Saturday
	StartClock string `json:"startClock"`
	EndClock   string `json:"endClock"`
	RoomID     string `json:"roomId"`
	TeacherID  string `json:"teacherId"`
	Mode       string `json:"mode"`
	FromDate   string `json:"fromDate"`
	ToDate     string `json:"toDate"`
}

// validatePattern checks weekdays, clocks, mode and the date range.
func validatePattern(in PatternInput) error {
	if len(in.Weekdays) == 0 {
		return apperr.Validation("at least one weekday is required")
	}
	for _, d := range in.Weekdays {
		if d < 0 || d > 6 {
			return apperr.Validation("weekdays must be between 0 (Sunday) and 6 (Saturday)")
		}
	}
	sh, sm, err1 := timex.ParseClock(in.StartClock)
	eh, em, err2 := timex.ParseClock(in.EndClock)
	if err1 != nil || err2 != nil || eh*60+em <= sh*60+sm {
		return apperr.Validation("startClock/endClock must be HH:MM and end must be after start")
	}
	if in.Mode != domain.ModeInPerson && in.Mode != domain.ModeOnline {
		return apperr.Validation("mode must be inperson or online")
	}
	from, err1 := timex.ParseDate(in.FromDate)
	to, err2 := timex.ParseDate(in.ToDate)
	if err1 != nil || err2 != nil || to.Before(from) {
		return apperr.Validation("fromDate/toDate must be YYYY-MM-DD with toDate on or after fromDate")
	}
	if to.Sub(from).Hours() > 24*366 {
		return apperr.Validation("a pattern may span at most one year")
	}
	return nil
}

// CreatePattern validates and stores a schedule pattern for a course.
func (s *Service) CreatePattern(ctx context.Context, courseID string, in PatternInput, by string) (*domain.SchedulePattern, error) {
	c, err := s.courses.Get(ctx, courseID)
	if err != nil {
		return nil, err
	}
	if err := validatePattern(in); err != nil {
		return nil, err
	}
	teacher := in.TeacherID
	if teacher == "" && len(c.TeacherIDs) > 0 {
		teacher = c.TeacherIDs[0]
	}
	room := in.RoomID
	if room == "" && in.Mode == domain.ModeInPerson {
		room = c.DefaultRoomID
	}
	p := &domain.SchedulePattern{CourseID: courseID, Weekdays: in.Weekdays, StartClock: in.StartClock, EndClock: in.EndClock,
		RoomID: room, TeacherID: teacher, Mode: in.Mode, FromDate: in.FromDate, ToDate: in.ToDate, Active: true}
	p.CreatedBy = by
	if err := s.patterns.Insert(ctx, p); err != nil {
		return nil, err
	}
	return p, nil
}

// ListPatterns returns the schedule patterns of a course.
func (s *Service) ListPatterns(ctx context.Context, courseID string) ([]domain.SchedulePattern, error) {
	return s.patterns.Find(ctx, bson.M{"courseId": courseID}, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: 1}}})
}

// GetPattern returns one pattern.
func (s *Service) GetPattern(ctx context.Context, id string) (*domain.SchedulePattern, error) {
	return s.patterns.Get(ctx, id)
}

// UpdatePattern applies a partial update (does not touch generated sessions).
func (s *Service) UpdatePattern(ctx context.Context, id string, set bson.M) error {
	return s.patterns.Update(ctx, id, set)
}

// DeletePattern soft-deletes a pattern (generated sessions are kept).
func (s *Service) DeletePattern(ctx context.Context, id string) error {
	return s.patterns.SoftDelete(ctx, id)
}
