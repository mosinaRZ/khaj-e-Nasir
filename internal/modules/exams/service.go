// Package exams manages in-person exams and their reminder system:
// per-exam reminder rules (in-app and SMS) executed by persistent jobs,
// automatic notices when an exam is rescheduled or cancelled, conflict
// warnings and an SMS cost preview.
package exams

import (
	"context"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/jobs"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/scheduling"
	"khajenasir-man/internal/modules/sms"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/mongox"
)

// CourseSource reads courses and members (implemented by courses).
type CourseSource interface {
	Get(ctx context.Context, id string) (*domain.Course, error)
	MemberIDs(ctx context.Context, courseID string) ([]string, error)
}

// SettingsReader gives access to settings and holidays (implemented by settings).
type SettingsReader interface {
	App(ctx context.Context) (domain.AppSettings, error)
	HolidayOn(ctx context.Context, date string) (*domain.Holiday, error)
}

// Scheduler registers and schedules persistent jobs (implemented by jobs).
type Scheduler interface {
	Schedule(ctx context.Context, kind, key string, runAt time.Time, payload map[string]any) error
	CancelPrefix(ctx context.Context, prefix string) (int64, error)
	Register(kind string, h jobs.HandlerFunc)
}

// Directory resolves phones and guardians (implemented by users).
type Directory interface {
	PhonesFor(ctx context.Context, userIDs []string, includeGuardians bool) ([]string, error)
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

// Deps bundles the collaborators of the exams service.
type Deps struct {
	Courses   CourseSource
	Settings  SettingsReader
	Scheduler Scheduler
	Directory Directory
	SMS       SMSQueue
	Notifier  Notifier
	Checker   *scheduling.Checker
}

// Service implements exam business logic.
type Service struct {
	store *mongox.Store[domain.ExamEvent]
	deps  Deps
}

// jobKind is the scheduled-job kind used for exam reminders.
const jobKind = "exam_reminder"

// NewService creates the exams service and registers the reminder job handler.
func NewService(c *mongox.Client, d Deps) *Service {
	s := &Service{store: mongox.NewStore[domain.ExamEvent](c.DB, domain.ColExams), deps: d}
	d.Scheduler.Register(jobKind, s.runReminder)
	return s
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	return mongox.EnsureIndexes(ctx, s.store.Col(), mongox.Idx("courseId", "startsAt"), mongox.Idx("roomId", "startsAt"), mongox.Idx("status", "startsAt"))
}

// Get returns one exam.
func (s *Service) Get(ctx context.Context, id string) (*domain.ExamEvent, error) {
	return s.store.Get(ctx, id)
}

// Target resolves /…/{name} (an exam ID) to its course for permission checks.
func (s *Service) Target(name string) httpx.TargetFunc {
	return func(r httpxRequest) (authctx.Target, error) {
		e, err := s.store.Get(r.Context(), r.PathValue(name))
		if err != nil {
			return authctx.Target{}, err
		}
		return authctx.Course(e.CourseID), nil
	}
}
