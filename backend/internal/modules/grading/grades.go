package grading

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/logx"
	"khajenasir-man/internal/platform/mongox"
)

// defaultMaxScore is the default grade scale (out of 20).
const defaultMaxScore = 20.0

// GradeInput is one grade submitted by a teacher.
type GradeInput struct {
	StudentID    string  `json:"studentId"`
	Title        string  `json:"title"`
	Score        float64 `json:"score"`
	MaxScore     float64 `json:"maxScore"`
	Kind         string  `json:"kind"`
	AssignmentID string  `json:"assignmentId"`
	ExamID       string  `json:"examId"`
	Delivered    *bool   `json:"delivered"`
	Note         string  `json:"note"`
}

// RecordGrades stores grades for students of a course. An entry linked to an
// assignment or exam is updated if one already exists for that student.
func (s *Service) RecordGrades(ctx context.Context, courseID string, in []GradeInput, by string) ([]domain.GradeEntry, []domain.GradeEntry, error) {
	var created, updated []domain.GradeEntry
	for _, g := range in {
		if err := s.validateGrade(ctx, courseID, &g); err != nil {
			return nil, nil, err
		}
		cur, err := s.existing(ctx, courseID, g)
		if err != nil {
			return nil, nil, err
		}
		if cur != nil {
			set := bson.M{"score": g.Score, "maxScore": g.MaxScore, "note": g.Note, "title": g.Title, "recordedBy": by}
			if g.Delivered != nil {
				set["delivered"] = *g.Delivered
			}
			if err := s.grades.Update(ctx, cur.ID, set); err != nil {
				return nil, nil, err
			}
			next, _ := s.grades.Get(ctx, cur.ID)
			updated = append(updated, *next)
			s.afterGrade(ctx, next, by)
			continue
		}
		e := &domain.GradeEntry{CourseID: courseID, StudentID: g.StudentID, Title: g.Title, Score: g.Score, MaxScore: g.MaxScore,
			Kind: g.Kind, AssignmentID: g.AssignmentID, ExamID: g.ExamID, Delivered: g.Delivered, Note: g.Note, RecordedBy: by}
		e.CreatedBy = by
		if err := s.grades.Insert(ctx, e); err != nil {
			return nil, nil, err
		}
		created = append(created, *e)
		s.afterGrade(ctx, e, by)
	}
	return created, updated, nil
}

// validateGrade normalises and checks one grade input.
func (s *Service) validateGrade(ctx context.Context, courseID string, g *GradeInput) error {
	if g.MaxScore == 0 {
		g.MaxScore = defaultMaxScore
	}
	if g.Kind == "" {
		g.Kind = domain.GradeKindOther
	}
	switch g.Kind {
	case domain.GradeKindAssignment, domain.GradeKindExam, domain.GradeKindOther:
	default:
		return apperr.Validation("kind must be assignment, exam_inperson or other")
	}
	g.Title = strings.TrimSpace(g.Title)
	if g.Title == "" {
		return apperr.Validation("title is required")
	}
	if g.MaxScore <= 0 || g.Score < 0 || g.Score > g.MaxScore {
		return apperr.Validation("score must be between 0 and maxScore")
	}
	if !s.deps.Courses.IsMember(ctx, courseID, g.StudentID) {
		return apperr.Validation("student " + g.StudentID + " is not a member of this course")
	}
	return nil
}

// existing finds a previously recorded grade for the same assignment/exam and student.
func (s *Service) existing(ctx context.Context, courseID string, g GradeInput) (*domain.GradeEntry, error) {
	switch {
	case g.AssignmentID != "":
		return s.grades.FindOneOrNil(ctx, bson.M{"courseId": courseID, "assignmentId": g.AssignmentID, "studentId": g.StudentID})
	case g.ExamID != "":
		return s.grades.FindOneOrNil(ctx, bson.M{"courseId": courseID, "examId": g.ExamID, "studentId": g.StudentID})
	}
	return nil, nil
}

// afterGrade publishes the event and notifies the student and guardians.
func (s *Service) afterGrade(ctx context.Context, e *domain.GradeEntry, by string) {
	s.deps.Bus.Publish(ctx, events.TopicGradeRecorded, events.GradeRecorded{GradeID: e.ID, CourseID: e.CourseID,
		StudentID: e.StudentID, Kind: e.Kind, AssignmentID: e.AssignmentID, Delivered: e.Delivered, Actor: by})
	logx.IfErr(s.deps.Notifier.Notify(ctx, s.recipients(ctx, []string{e.StudentID}), notifications.Notice{Type: "grade.recorded",
		Title: "نمره ثبت شد: " + e.Title, Data: map[string]any{"gradeId": e.ID, "courseId": e.CourseID, "studentId": e.StudentID}}), "grade notification failed")
}

// GetGrade returns one grade entry.
func (s *Service) GetGrade(ctx context.Context, id string) (*domain.GradeEntry, error) {
	return s.grades.Get(ctx, id)
}

// UpdateGrade edits a recorded grade (the handler audits before/after).
func (s *Service) UpdateGrade(ctx context.Context, id string, set bson.M, by string) (*domain.GradeEntry, error) {
	cur, err := s.grades.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	score, max := cur.Score, cur.MaxScore
	if v, ok := set["score"].(float64); ok {
		score = v
	}
	if v, ok := set["maxScore"].(float64); ok {
		max = v
	}
	if max <= 0 || score < 0 || score > max {
		return nil, apperr.Validation("score must be between 0 and maxScore")
	}
	set["recordedBy"] = by
	if err := s.grades.Update(ctx, id, set); err != nil {
		return nil, err
	}
	next, err := s.grades.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	s.afterGrade(ctx, next, by)
	return next, nil
}

// ListCourseGrades returns grades of a course (optionally restricted to some students).
func (s *Service) ListCourseGrades(ctx context.Context, courseID string, onlyStudents []string) ([]domain.GradeEntry, error) {
	q := bson.M{"courseId": courseID}
	if onlyStudents != nil {
		q["studentId"] = bson.M{"$in": onlyStudents}
	}
	return s.grades.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}, Limit: 2000})
}

// ListStudentGrades returns a student's grades (optionally for one course).
func (s *Service) ListStudentGrades(ctx context.Context, studentID, courseID string) ([]domain.GradeEntry, error) {
	q := bson.M{"studentId": studentID}
	if courseID != "" {
		q["courseId"] = courseID
	}
	return s.grades.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}, Limit: 1000})
}

// Average returns the mean of score/maxScore scaled to 20 (0 when empty).
func Average(list []domain.GradeEntry) float64 {
	if len(list) == 0 {
		return 0
	}
	var sum float64
	for _, g := range list {
		sum += g.Score / g.MaxScore * 20
	}
	return sum / float64(len(list))
}
