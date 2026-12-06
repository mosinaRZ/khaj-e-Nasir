// Package settings manages organisation setup data: rooms, terms, official
// holidays and the application settings singleton.
package settings

import (
	"context"
	"sync"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// cacheTTL is how long the application settings are cached in memory.
const cacheTTL = 30 * time.Second

// Service provides access to rooms, terms, holidays and app settings.
type Service struct {
	rooms    *mongox.Store[domain.Room]
	terms    *mongox.Store[domain.Term]
	holidays *mongox.Store[domain.Holiday]
	app      *mongox.Store[domain.AppSettings]

	mu       sync.Mutex
	cached   *domain.AppSettings
	cachedAt time.Time
}

// NewService creates the settings service.
func NewService(c *mongox.Client) *Service {
	return &Service{
		rooms:    mongox.NewStore[domain.Room](c.DB, domain.ColRooms),
		terms:    mongox.NewStore[domain.Term](c.DB, domain.ColTerms),
		holidays: mongox.NewStore[domain.Holiday](c.DB, domain.ColHolidays),
		app:      mongox.NewStore[domain.AppSettings](c.DB, domain.ColSettings),
	}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.rooms.Col(), mongox.Idx("name")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.terms.Col(), mongox.Idx("-startsAt")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.holidays.Col(), mongox.Idx("date"))
}

// App returns the application settings (cached; created with defaults on first use).
func (s *Service) App(ctx context.Context) (domain.AppSettings, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.cached != nil && time.Since(s.cachedAt) < cacheTTL {
		return *s.cached, nil
	}
	cur, err := s.app.FindOneOrNil(ctx, map[string]any{"_id": "app"})
	if err != nil {
		return domain.AppSettings{}, err
	}
	if cur == nil {
		d := domain.DefaultSettings()
		if err := s.app.Insert(ctx, &d); err != nil {
			return domain.AppSettings{}, err
		}
		cur = &d
	}
	s.cached, s.cachedAt = cur, time.Now()
	return *cur, nil
}

// SaveApp validates and stores new application settings.
func (s *Service) SaveApp(ctx context.Context, in domain.AppSettings) (domain.AppSettings, error) {
	if err := validateApp(in); err != nil {
		return domain.AppSettings{}, err
	}
	if _, err := s.App(ctx); err != nil {
		return domain.AppSettings{}, err
	}
	set := map[string]any{
		"lateGraceMinutes": in.LateGraceMinutes, "maxDevices": in.MaxDevices,
		"attendanceEditHours": in.AttendanceEditHours, "bulkSmsApproval": in.BulkSMSApproval,
		"recordingRetentionDays": in.RecordingRetentionDays, "examReminderDefaults": in.ExamReminderDefaults,
		"minAppVersion": nonNil(in.MinAppVersion), "latestAppVersion": nonNil(in.LatestAppVersion),
		"updateUrl": nonNil(in.UpdateURL),
	}
	if err := s.app.Update(ctx, "app", set); err != nil {
		return domain.AppSettings{}, err
	}
	s.mu.Lock()
	s.cached = nil
	s.mu.Unlock()
	return s.App(ctx)
}

// nonNil turns a nil map into an empty one so it is stored as {}.
func nonNil(m map[string]string) map[string]string {
	if m == nil {
		return map[string]string{}
	}
	return m
}

// validateApp checks value ranges of the application settings.
func validateApp(in domain.AppSettings) error {
	switch {
	case in.LateGraceMinutes < 0 || in.LateGraceMinutes > 120:
		return apperr.Validation("lateGraceMinutes must be between 0 and 120")
	case in.MaxDevices < 1 || in.MaxDevices > 10:
		return apperr.Validation("maxDevices must be between 1 and 10")
	case in.AttendanceEditHours < 1 || in.AttendanceEditHours > 720:
		return apperr.Validation("attendanceEditHours must be between 1 and 720")
	case in.RecordingRetentionDays < 1 || in.RecordingRetentionDays > 365:
		return apperr.Validation("recordingRetentionDays must be between 1 and 365")
	}
	return ValidateReminders(in.ExamReminderDefaults)
}

// ValidateReminders checks a list of exam reminder rules.
func ValidateReminders(rules []domain.ReminderRule) error {
	for _, r := range rules {
		if r.OffsetMinutes <= 0 || r.OffsetMinutes > 60*24*30 {
			return apperr.Validation("reminder offsetMinutes must be between 1 and 43200")
		}
		if r.Recipients != "students" && r.Recipients != "guardians" && r.Recipients != "both" {
			return apperr.Validation("reminder recipients must be students, guardians or both")
		}
		for _, ch := range r.Channels {
			if ch != "app" && ch != "sms" {
				return apperr.Validation("reminder channel must be app or sms")
			}
		}
	}
	return nil
}
