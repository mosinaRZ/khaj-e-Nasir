package attendance

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// CreateNotice stores an "I will be absent" notice for an upcoming session.
// A later absence is then marked as excused.
func (s *Service) CreateNotice(ctx context.Context, sessionID, studentID, reason, by string) (*domain.AbsenceNotice, error) {
	sess, err := s.deps.Sessions.Get(ctx, sessionID)
	if err != nil {
		return nil, err
	}
	if !s.deps.Courses.IsMember(ctx, sess.CourseID, studentID) {
		return nil, apperr.Validation("the student is not a member of this course")
	}
	if sess.Status != domain.SessionPlanned || !sess.StartsAt.After(timex.Now()) {
		return nil, apperr.Conflict("a notice can only be filed for an upcoming planned session")
	}
	n := &domain.AbsenceNotice{SessionID: sessionID, CourseID: sess.CourseID, StudentID: studentID,
		Reason: strings.TrimSpace(reason), NotedBy: by}
	n.CreatedBy = by
	if err := s.notices.Insert(ctx, n); err != nil {
		return nil, err
	}
	return n, nil
}

// DeleteNotice withdraws a notice before the session starts.
func (s *Service) DeleteNotice(ctx context.Context, sessionID, studentID string) error {
	sess, err := s.deps.Sessions.Get(ctx, sessionID)
	if err != nil {
		return err
	}
	if !sess.StartsAt.After(timex.Now()) {
		return apperr.Conflict("the session has already started")
	}
	n, err := s.notices.FindOne(ctx, bson.M{"sessionId": sessionID, "studentId": studentID})
	if err != nil {
		return err
	}
	return s.notices.SoftDelete(ctx, n.ID)
}

// ListNotices returns the absence notices of a session.
func (s *Service) ListNotices(ctx context.Context, sessionID string) ([]domain.AbsenceNotice, error) {
	return s.notices.Find(ctx, bson.M{"sessionId": sessionID}, mongox.FindOpts{})
}
