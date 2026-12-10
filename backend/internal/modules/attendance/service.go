// Package attendance records attendance manually (teacher or class monitor),
// derives present/late/absent from the delay and the 15-minute grace period,
// supports "I will be absent" notices, and triggers automatic SMS (student
// and guardian) and scoring through events.
package attendance

import (
	"context"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/sms"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/mongox"
)

// SessionSource reads sessions (implemented by sessions).
type SessionSource interface {
	Get(ctx context.Context, id string) (*domain.Session, error)
}

// CourseSource reads courses and membership (implemented by courses).
type CourseSource interface {
	Get(ctx context.Context, id string) (*domain.Course, error)
	IsMember(ctx context.Context, courseID, personID string) bool
	MemberIDs(ctx context.Context, courseID string) ([]string, error)
}

// SettingsReader gives access to application settings.
type SettingsReader interface {
	App(ctx context.Context) (domain.AppSettings, error)
}

// Directory resolves display names (implemented by users).
type Directory interface {
	DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
}

// SMSQueue enqueues SMS to users (implemented by sms).
type SMSQueue interface {
	EnqueueToUsers(ctx context.Context, userIDs []string, includeGuardians bool, req sms.Request) (int, error)
}

// Notifier creates in-app notifications (implemented by notifications).
type Notifier interface {
	Notify(ctx context.Context, userIDs []string, n notifications.Notice) error
}

// Guardians resolves the guardians of a student (implemented by users).
type Guardians interface {
	GuardiansOf(ctx context.Context, studentID string) ([]string, error)
}

// Deps bundles the collaborators of the attendance service.
type Deps struct {
	Sessions  SessionSource
	Courses   CourseSource
	Settings  SettingsReader
	Directory Directory
	SMS       SMSQueue
	Notifier  Notifier
	Guardians Guardians
	Bus       *events.Bus
}

// Service implements attendance business logic.
type Service struct {
	client  *mongox.Client
	records *mongox.Store[domain.Attendance]
	notices *mongox.Store[domain.AbsenceNotice]
	deps    Deps
}

// NewService creates the attendance service.
func NewService(c *mongox.Client, d Deps) *Service {
	return &Service{
		client:  c,
		records: mongox.NewStore[domain.Attendance](c.DB, domain.ColAttendance),
		notices: mongox.NewStore[domain.AbsenceNotice](c.DB, domain.ColAbsenceNotices),
		deps:    d,
	}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.records.Col(), mongox.Unique("sessionId", "studentId"),
		mongox.Idx("courseId", "studentId"), mongox.Idx("studentId", "-recordedAt")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.notices.Col(), mongox.UniqueLive("sessionId", "studentId"), mongox.Idx("studentId"))
}

// StatusFor derives the attendance status from the absent flag and the delay:
// arriving within the grace period counts as present; later is late.
func StatusFor(absent bool, delayMinutes, graceMinutes int) string {
	switch {
	case absent:
		return domain.AttAbsent
	case delayMinutes > graceMinutes:
		return domain.AttLate
	default:
		return domain.AttPresent
	}
}
