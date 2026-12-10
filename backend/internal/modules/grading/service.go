// Package grading manages assignments (title and details only; students do
// not submit in the app) and the grades teachers record per student after
// grading in person.
package grading

import (
	"context"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/mongox"
)

// CourseSource reads courses and membership (implemented by courses).
type CourseSource interface {
	Get(ctx context.Context, id string) (*domain.Course, error)
	IsMember(ctx context.Context, courseID, personID string) bool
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

// Deps bundles the collaborators of the grading service.
type Deps struct {
	Courses   CourseSource
	Guardians Guardians
	Notifier  Notifier
	Bus       *events.Bus
}

// Service implements assignment and grade logic.
type Service struct {
	assignments *mongox.Store[domain.Assignment]
	grades      *mongox.Store[domain.GradeEntry]
	deps        Deps
}

// NewService creates the grading service.
func NewService(c *mongox.Client, d Deps) *Service {
	return &Service{
		assignments: mongox.NewStore[domain.Assignment](c.DB, domain.ColAssignments),
		grades:      mongox.NewStore[domain.GradeEntry](c.DB, domain.ColGrades),
		deps:        d,
	}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.assignments.Col(), mongox.Idx("courseId", "-createdAt")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.grades.Col(), mongox.Idx("courseId", "studentId"), mongox.Idx("studentId", "-createdAt"),
		mongox.Idx("assignmentId", "studentId"), mongox.Idx("examId", "studentId"))
}

// courseOfAssignment returns the course ID of an assignment.
func (s *Service) courseOfAssignment(ctx context.Context, id string) (string, error) {
	a, err := s.assignments.Get(ctx, id)
	if err != nil {
		return "", err
	}
	return a.CourseID, nil
}

// courseOfGrade returns the course ID of a grade entry.
func (s *Service) courseOfGrade(ctx context.Context, id string) (string, error) {
	g, err := s.grades.Get(ctx, id)
	if err != nil {
		return "", err
	}
	return g.CourseID, nil
}

// AssignmentTarget resolves /…/{name} (an assignment ID) to its course.
func (s *Service) AssignmentTarget(name string) httpx.TargetFunc {
	return func(r httpxRequest) (authctx.Target, error) {
		id, err := s.courseOfAssignment(r.Context(), r.PathValue(name))
		if err != nil {
			return authctx.Target{}, err
		}
		return authctx.Course(id), nil
	}
}

// GradeTarget resolves /…/{name} (a grade ID) to its course.
func (s *Service) GradeTarget(name string) httpx.TargetFunc {
	return func(r httpxRequest) (authctx.Target, error) {
		id, err := s.courseOfGrade(r.Context(), r.PathValue(name))
		if err != nil {
			return authctx.Target{}, err
		}
		return authctx.Course(id), nil
	}
}

// recipients returns students and their guardians for in-app notices.
func (s *Service) recipients(ctx context.Context, studentIDs []string) []string {
	out := append([]string(nil), studentIDs...)
	for _, id := range studentIDs {
		if gs, err := s.deps.Guardians.GuardiansOf(ctx, id); err == nil {
			out = append(out, gs...)
		}
	}
	return out
}
