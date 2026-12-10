// Package sessions manages the individual meetings of a course: generation
// from schedule patterns, editing with conflict checks, the status state
// machine (planned, in progress, held, suspended, cancelled, not held),
// makeup sessions and member notifications.
package sessions

import (
	"context"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/scheduling"
	"khajenasir-man/internal/modules/sms"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/mongox"
)

// CourseSource reads courses and schedule patterns (implemented by courses).
type CourseSource interface {
	Get(ctx context.Context, id string) (*domain.Course, error)
	GetPattern(ctx context.Context, id string) (*domain.SchedulePattern, error)
	MemberIDs(ctx context.Context, courseID string) ([]string, error)
}

// HolidayReader looks up holidays by Gregorian date (implemented by settings).
type HolidayReader interface {
	HolidayOn(ctx context.Context, date string) (*domain.Holiday, error)
}

// Guardians resolves the guardians of a student (implemented by users).
type Guardians interface {
	GuardiansOf(ctx context.Context, studentID string) ([]string, error)
}

// SMSQueue enqueues SMS to users (implemented by sms).
type SMSQueue interface {
	EnqueueToUsers(ctx context.Context, userIDs []string, includeGuardians bool, req sms.Request) (int, error)
}

// Notifier creates in-app notifications (implemented by notifications).
type Notifier interface {
	Notify(ctx context.Context, userIDs []string, n notifications.Notice) error
}

// Deps bundles the collaborators of the sessions service.
type Deps struct {
	Courses   CourseSource
	Holidays  HolidayReader
	Guardians Guardians
	SMS       SMSQueue
	Notifier  Notifier
	Checker   *scheduling.Checker
	Bus       *events.Bus
}

// Service implements session business logic.
type Service struct {
	store *mongox.Store[domain.Session]
	deps  Deps
}

// NewService creates the sessions service.
func NewService(c *mongox.Client, d Deps) *Service {
	return &Service{store: mongox.NewStore[domain.Session](c.DB, domain.ColSessions), deps: d}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	return mongox.EnsureIndexes(ctx, s.store.Col(),
		mongox.Idx("courseId", "startsAt"), mongox.Idx("roomId", "startsAt"),
		mongox.Idx("teacherId", "startsAt"), mongox.Idx("patternId", "startsAt"),
		mongox.Idx("status", "startsAt"))
}

// Get returns one session.
func (s *Service) Get(ctx context.Context, id string) (*domain.Session, error) {
	return s.store.Get(ctx, id)
}

// CourseOf returns the course ID of a session (used for permission targets).
func (s *Service) CourseOf(ctx context.Context, sessionID string) (string, error) {
	sess, err := s.store.Get(ctx, sessionID)
	if err != nil {
		return "", err
	}
	return sess.CourseID, nil
}

// TargetFromPath builds a TargetFunc that resolves the course of the session
// named by a path value, so routes can require course-scoped permissions.
func (s *Service) TargetFromPath(name string) httpx.TargetFunc {
	return func(r httpxRequest) (authctx.Target, error) {
		id, err := s.CourseOf(r.Context(), r.PathValue(name))
		if err != nil {
			return authctx.Target{}, err
		}
		return authctx.Course(id), nil
	}
}

// requireOpen is a guard used by edits and status changes: the session
// must still be editable (not in a terminal state).
func requireOpen(st string) error {
	switch st {
	case domain.SessionHeld, domain.SessionCancelled, domain.SessionNotHeld:
		return apperr.Conflict("the session is already finished and cannot be changed")
	}
	return nil
}
