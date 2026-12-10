package grading

import (
	"context"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/logx"
	"khajenasir-man/internal/platform/mongox"
)

// AssignmentInput is the payload to create an assignment.
type AssignmentInput struct {
	Title       string     `json:"title"`
	Description string     `json:"description"`
	DueAt       *time.Time `json:"dueAt"`
	SessionID   string     `json:"sessionId"`
}

// CreateAssignment stores a new assignment and notifies the class.
func (s *Service) CreateAssignment(ctx context.Context, courseID string, in AssignmentInput, by string) (*domain.Assignment, error) {
	if strings.TrimSpace(in.Title) == "" {
		return nil, apperr.Validation("title is required")
	}
	c, err := s.deps.Courses.Get(ctx, courseID)
	if err != nil {
		return nil, err
	}
	a := &domain.Assignment{CourseID: courseID, Title: strings.TrimSpace(in.Title), Description: in.Description,
		SessionID: in.SessionID, Status: "published"}
	if in.DueAt != nil {
		d := in.DueAt.UTC()
		a.DueAt = &d
	}
	a.CreatedBy = by
	if err := s.assignments.Insert(ctx, a); err != nil {
		return nil, err
	}
	members, _ := s.deps.Courses.MemberIDs(ctx, courseID)
	logx.IfErr(s.deps.Notifier.Notify(ctx, s.recipients(ctx, members), notifications.Notice{Type: "assignment.new",
		Title: "تکلیف جدید: " + a.Title, Body: c.Name, Data: map[string]any{"assignmentId": a.ID, "courseId": courseID}}), "assignment notification failed")
	return a, nil
}

// GetAssignment returns one assignment.
func (s *Service) GetAssignment(ctx context.Context, id string) (*domain.Assignment, error) {
	return s.assignments.Get(ctx, id)
}

// ListAssignments returns a course's assignments, newest first.
func (s *Service) ListAssignments(ctx context.Context, courseID string, includeArchived bool) ([]domain.Assignment, error) {
	q := bson.M{"courseId": courseID}
	if !includeArchived {
		q["status"] = "published"
	}
	return s.assignments.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}})
}

// UpdateAssignment applies a partial update.
func (s *Service) UpdateAssignment(ctx context.Context, id string, set bson.M) (*domain.Assignment, error) {
	if err := s.assignments.Update(ctx, id, set); err != nil {
		return nil, err
	}
	return s.assignments.Get(ctx, id)
}

// AddAttachment appends an uploaded file to an assignment (max 5 files).
func (s *Service) AddAttachment(ctx context.Context, id string, att domain.Attachment) error {
	a, err := s.assignments.Get(ctx, id)
	if err != nil {
		return err
	}
	if len(a.Attachments) >= 5 {
		return apperr.Conflict("an assignment can have at most 5 attachments")
	}
	_, err = s.assignments.Raw(ctx, bson.M{"_id": id}, bson.M{"$push": bson.M{"attachments": att}}, false)
	return err
}

// DueBetween returns published assignments of the given courses whose due
// date falls in [from, to) (used by the calendar).
func (s *Service) DueBetween(ctx context.Context, courseIDs []string, from, to time.Time) ([]domain.Assignment, error) {
	if len(courseIDs) == 0 {
		return []domain.Assignment{}, nil
	}
	return s.assignments.Find(ctx, bson.M{"courseId": bson.M{"$in": courseIDs}, "status": "published", "dueAt": bson.M{"$gte": from, "$lt": to}},
		mongox.FindOpts{Sort: bson.D{{Key: "dueAt", Value: 1}}, Limit: 500})
}
