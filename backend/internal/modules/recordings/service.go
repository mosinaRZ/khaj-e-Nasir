// Package recordings serves recorded live classes (list, stream, download
// for course members) and enforces the retention policy: recording files are
// deleted one week after the course's last session, while the course,
// sessions, attendance and recording metadata remain.
package recordings

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/jobs"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/mongox"
	"khajenasir-man/internal/platform/storage"
)

// SessionSource finds when a course's last session ends (implemented by sessions).
type SessionSource interface {
	LastSessionEnd(ctx context.Context, courseID string) (time.Time, bool, error)
}

// CourseSource reads courses and members (implemented by courses).
type CourseSource interface {
	Get(ctx context.Context, id string) (*domain.Course, error)
	MemberIDs(ctx context.Context, courseID string) ([]string, error)
}

// Guardians resolves the guardians of a student (implemented by users).
type Guardians interface {
	GuardiansOf(ctx context.Context, studentID string) ([]string, error)
}

// Notifier creates in-app notifications (implemented by notifications).
type Notifier interface {
	Notify(ctx context.Context, userIDs []string, n notifications.Notice) error
}

// SettingsReader gives access to application settings.
type SettingsReader interface {
	App(ctx context.Context) (domain.AppSettings, error)
}

// Scheduler registers and schedules persistent jobs (implemented by jobs).
type Scheduler interface {
	Schedule(ctx context.Context, kind, key string, runAt time.Time, payload map[string]any) error
	Register(kind string, h jobs.HandlerFunc)
}

// Deps bundles the collaborators of the recordings service.
type Deps struct {
	Sessions  SessionSource
	Courses   CourseSource
	Guardians Guardians
	Notifier  Notifier
	Settings  SettingsReader
	Scheduler Scheduler
	Files     *storage.Local
}

// Job kinds and timing constants.
const (
	kindPurge  = "recording_purge"
	kindNotice = "recording_purge_notice"
	noticeLead = 48 * time.Hour
)

// Service implements recording access and retention.
type Service struct {
	recs *mongox.Store[domain.Recording]
	deps Deps
}

// NewService creates the service and registers the retention job handlers.
func NewService(c *mongox.Client, d Deps) *Service {
	s := &Service{recs: mongox.NewStore[domain.Recording](c.DB, domain.ColRecordings), deps: d}
	d.Scheduler.Register(kindPurge, s.runPurge)
	d.Scheduler.Register(kindNotice, s.runNotice)
	return s
}

// Subscribe recomputes the purge schedule whenever a course's sessions change.
func (s *Service) Subscribe(bus *events.Bus) {
	bus.Subscribe(events.TopicCourseSessions, func(ctx context.Context, p any) error {
		if e, ok := p.(events.CourseSessionsChanged); ok {
			return s.RecomputePurge(ctx, e.CourseID)
		}
		return nil
	})
}

// Get returns one recording.
func (s *Service) Get(ctx context.Context, id string) (*domain.Recording, error) {
	return s.recs.Get(ctx, id)
}

// Target resolves /…/{name} (a recording ID) to its course for permission checks.
func (s *Service) Target(name string) httpx.TargetFunc {
	return func(r httpxRequest) (authctx.Target, error) {
		rec, err := s.recs.Get(r.Context(), r.PathValue(name))
		if err != nil {
			return authctx.Target{}, err
		}
		return authctx.Course(rec.CourseID), nil
	}
}

// ListByCourse returns a course's recordings, newest first.
func (s *Service) ListByCourse(ctx context.Context, courseID string) ([]domain.Recording, error) {
	return s.recs.Find(ctx, bson.M{"courseId": courseID}, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}, Limit: 500})
}

// retentionDays returns the configured retention in days.
func (s *Service) retentionDays(ctx context.Context) int {
	app, err := s.deps.Settings.App(ctx)
	if err != nil || app.RecordingRetentionDays < 1 {
		return 7
	}
	return app.RecordingRetentionDays
}

// purgeTime is the instant after which a course's recording files are deleted.
func (s *Service) purgeTime(ctx context.Context, courseID string) (time.Time, bool) {
	end, ok, err := s.deps.Sessions.LastSessionEnd(ctx, courseID)
	if err != nil || !ok {
		return time.Time{}, false
	}
	return end.Add(time.Duration(s.retentionDays(ctx)) * 24 * time.Hour), true
}

// RecomputePurge (re)schedules the purge and the 2-day warning of a course.
// A job already past its time is rescheduled only when new sessions moved it.
func (s *Service) RecomputePurge(ctx context.Context, courseID string) error {
	at, ok := s.purgeTime(ctx, courseID)
	if !ok {
		return nil
	}
	payload := map[string]any{"courseId": courseID}
	if err := s.deps.Scheduler.Schedule(ctx, kindPurge, "recpurge:"+courseID, at, payload); err != nil {
		return err
	}
	if warn := at.Add(-noticeLead); warn.After(timex.Now()) {
		return s.deps.Scheduler.Schedule(ctx, kindNotice, "recnotice:"+courseID, warn, payload)
	}
	return nil
}
