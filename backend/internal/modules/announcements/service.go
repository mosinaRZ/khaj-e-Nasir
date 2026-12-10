// Package announcements publishes one-way notices to the whole institute or
// to one course and notifies the audience in-app.
package announcements

import (
	"context"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/logx"
	"khajenasir-man/internal/platform/mongox"
)

// Directory lists users to notify (implemented by users).
type Directory interface {
	ActiveUserIDs(ctx context.Context) ([]string, error)
	GuardiansOf(ctx context.Context, studentID string) ([]string, error)
}

// CourseSource reads courses and visibility (implemented by courses).
type CourseSource interface {
	Get(ctx context.Context, id string) (*domain.Course, error)
	MemberIDs(ctx context.Context, courseID string) ([]string, error)
	VisibleCourseIDs(ctx context.Context, userID string) ([]string, error)
}

// Notifier creates in-app notifications (implemented by notifications).
type Notifier interface {
	Notify(ctx context.Context, userIDs []string, n notifications.Notice) error
}

// Service implements announcement logic.
type Service struct {
	store   *mongox.Store[domain.Announcement]
	dir     Directory
	courses CourseSource
	notif   Notifier
}

// Input is the payload to create an announcement.
type Input struct {
	Title     string     `json:"title"`
	Body      string     `json:"body"`
	ScopeKind string     `json:"scopeKind"` // org | course
	CourseID  string     `json:"courseId"`
	Pinned    bool       `json:"pinned"`
	ExpiresAt *time.Time `json:"expiresAt"`
}

// NewService creates the announcements service.
func NewService(c *mongox.Client, dir Directory, courses CourseSource, n Notifier) *Service {
	return &Service{store: mongox.NewStore[domain.Announcement](c.DB, domain.ColAnnouncements), dir: dir, courses: courses, notif: n}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	return mongox.EnsureIndexes(ctx, s.store.Col(), mongox.Idx("scopeKind", "courseId", "-publishAt"))
}

// Create validates, stores and announces a notice to its audience.
func (s *Service) Create(ctx context.Context, in Input, by string) (*domain.Announcement, error) {
	if strings.TrimSpace(in.Title) == "" || strings.TrimSpace(in.Body) == "" {
		return nil, apperr.Validation("title and body are required")
	}
	if in.ScopeKind != domain.ScopeOrg && in.ScopeKind != domain.ScopeCourse {
		return nil, apperr.Validation("scopeKind must be org or course")
	}
	if in.ScopeKind == domain.ScopeCourse && in.CourseID == "" {
		return nil, apperr.Validation("courseId is required for course announcements")
	}
	a := &domain.Announcement{Title: strings.TrimSpace(in.Title), Body: in.Body, ScopeKind: in.ScopeKind, CourseID: in.CourseID,
		Pinned: in.Pinned, PublishAt: timex.Now()}
	if in.ExpiresAt != nil {
		e := in.ExpiresAt.UTC()
		a.ExpiresAt = &e
	}
	a.CreatedBy = by
	if err := s.store.Insert(ctx, a); err != nil {
		return nil, err
	}
	s.announce(ctx, a)
	return a, nil
}

// announce notifies the announcement's audience in-app.
func (s *Service) announce(ctx context.Context, a *domain.Announcement) {
	var ids []string
	if a.ScopeKind == domain.ScopeOrg {
		ids, _ = s.dir.ActiveUserIDs(ctx)
	} else {
		members, _ := s.courses.MemberIDs(ctx, a.CourseID)
		ids = append(ids, members...)
		for _, m := range members {
			if gs, err := s.dir.GuardiansOf(ctx, m); err == nil {
				ids = append(ids, gs...)
			}
		}
		if c, err := s.courses.Get(ctx, a.CourseID); err == nil {
			ids = append(ids, c.TeacherIDs...)
		}
	}
	logx.IfErr(s.notif.Notify(ctx, ids, notifications.Notice{Type: "announcement", Title: a.Title, Body: a.Body,
		Data: map[string]any{"announcementId": a.ID, "courseId": a.CourseID}}), "announcement notification failed")
}

// Get returns one announcement.
func (s *Service) Get(ctx context.Context, id string) (*domain.Announcement, error) {
	return s.store.Get(ctx, id)
}

// Update applies a partial update.
func (s *Service) Update(ctx context.Context, id string, set bson.M) (*domain.Announcement, error) {
	if err := s.store.Update(ctx, id, set); err != nil {
		return nil, err
	}
	return s.store.Get(ctx, id)
}

// Delete soft-deletes an announcement.
func (s *Service) Delete(ctx context.Context, id string) error { return s.store.SoftDelete(ctx, id) }

// ListVisible returns active announcements for a user: institute-wide ones
// plus those of the user's courses (all of them when all is true), pinned first.
func (s *Service) ListVisible(ctx context.Context, userID string, all bool) ([]domain.Announcement, error) {
	now := timex.Now()
	scope := []bson.M{{"scopeKind": domain.ScopeOrg}}
	if all {
		scope = append(scope, bson.M{"scopeKind": domain.ScopeCourse})
	} else {
		ids, err := s.courses.VisibleCourseIDs(ctx, userID)
		if err != nil {
			return nil, err
		}
		scope = append(scope, bson.M{"scopeKind": domain.ScopeCourse, "courseId": bson.M{"$in": ids}})
	}
	q := bson.M{"$and": []bson.M{{"$or": scope}, {"$or": []bson.M{{"expiresAt": nil}, {"expiresAt": bson.M{"$gt": now}}}}}}
	return s.store.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "pinned", Value: -1}, {Key: "publishAt", Value: -1}}, Limit: 200})
}
