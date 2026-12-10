// Package reports composes the academic statistics shown to students,
// guardians, teachers and the head: per-student and per-course reports, the
// institute dashboard and CSV exports.
package reports

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/attendance"
	"khajenasir-man/internal/modules/finance"
	"khajenasir-man/internal/modules/grading"
	"khajenasir-man/internal/modules/scoring"
	"khajenasir-man/internal/platform/mongox"
)

// Users is the subset of the users module needed here.
type Users interface {
	Get(ctx context.Context, id string) (*domain.User, error)
	DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
	ActiveStudentNames(ctx context.Context) (map[string]string, error)
	CountByKind(ctx context.Context) (map[string]int64, error)
}

// Courses is the subset of the courses module needed here.
type Courses interface {
	Get(ctx context.Context, id string) (*domain.Course, error)
	MemberIDs(ctx context.Context, courseID string) ([]string, error)
	CourseIDsOf(ctx context.Context, personIDs []string) ([]string, error)
	TeachingCourseIDs(ctx context.Context, userID string) ([]string, error)
}

// Sessions is the subset of the sessions module needed here.
type Sessions interface {
	CourseSessionCounts(ctx context.Context, courseID string) (total, held int64, err error)
}

// Deps bundles the collaborators of the reports service.
type Deps struct {
	Users      Users
	Courses    Courses
	Sessions   Sessions
	Attendance *attendance.Service
	Grading    *grading.Service
	Scoring    *scoring.Service
	Finance    *finance.Service
}

// Service builds reports.
type Service struct {
	d        Deps
	sessions *mongox.Store[domain.Session]
	records  *mongox.Store[domain.Attendance]
	courses  *mongox.Store[domain.Course]
}

// NewService creates the reports service.
func NewService(c *mongox.Client, d Deps) *Service {
	return &Service{
		d:        d,
		sessions: mongox.NewStore[domain.Session](c.DB, domain.ColSessions),
		records:  mongox.NewStore[domain.Attendance](c.DB, domain.ColAttendance),
		courses:  mongox.NewStore[domain.Course](c.DB, domain.ColCourses),
	}
}

// CourseProgress is a student's standing in one course.
type CourseProgress struct {
	CourseID      string            `json:"courseId"`
	CourseName    string            `json:"courseName"`
	SessionsTotal int64             `json:"sessionsTotal"`
	SessionsHeld  int64             `json:"sessionsHeld"`
	Attendance    *attendance.Stats `json:"attendance"`
	GradesAverage float64           `json:"gradesAverage"`
	GradesCount   int               `json:"gradesCount"`
}

// StudentReport is the detailed academic report of a student.
type StudentReport struct {
	StudentID     string                  `json:"studentId"`
	Name          string                  `json:"name"`
	Courses       []CourseProgress        `json:"courses"`
	Attendance    *attendance.Stats       `json:"attendance"`
	GradesAverage float64                 `json:"gradesAverage"`
	Score         *scoring.Summary        `json:"score"`
	TermScore     *scoring.Summary        `json:"termScore"`
	Finance       *finance.StudentSummary `json:"finance,omitempty"`
}

// StudentReportFor builds the report of one student.
func (s *Service) StudentReportFor(ctx context.Context, studentID string) (*StudentReport, error) {
	u, err := s.d.Users.Get(ctx, studentID)
	if err != nil {
		return nil, err
	}
	rep := &StudentReport{StudentID: studentID, Name: u.FullName(), Courses: []CourseProgress{}}
	if rep.Attendance, _, err = s.d.Attendance.StudentStats(ctx, studentID, ""); err != nil {
		return nil, err
	}
	courseIDs, err := s.d.Courses.CourseIDsOf(ctx, []string{studentID})
	if err != nil {
		return nil, err
	}
	for _, cid := range courseIDs {
		cp, err := s.progress(ctx, studentID, cid)
		if err != nil {
			return nil, err
		}
		rep.Courses = append(rep.Courses, *cp)
	}
	grades, err := s.d.Grading.ListStudentGrades(ctx, studentID, "")
	if err != nil {
		return nil, err
	}
	rep.GradesAverage = grading.Average(grades)
	if rep.Score, err = s.d.Scoring.Summarize(ctx, studentID, scoring.RangeAll, nil); err != nil {
		return nil, err
	}
	rep.TermScore, err = s.d.Scoring.Summarize(ctx, studentID, scoring.RangeTerm, nil)
	return rep, err
}

// progress computes a student's attendance, grades and session progress in a course.
func (s *Service) progress(ctx context.Context, studentID, courseID string) (*CourseProgress, error) {
	c, err := s.d.Courses.Get(ctx, courseID)
	if err != nil {
		return nil, err
	}
	total, held, err := s.d.Sessions.CourseSessionCounts(ctx, courseID)
	if err != nil {
		return nil, err
	}
	st, _, err := s.d.Attendance.StudentStats(ctx, studentID, courseID)
	if err != nil {
		return nil, err
	}
	grades, err := s.d.Grading.ListStudentGrades(ctx, studentID, courseID)
	if err != nil {
		return nil, err
	}
	return &CourseProgress{CourseID: courseID, CourseName: c.Name, SessionsTotal: total, SessionsHeld: held, Attendance: st,
		GradesAverage: grading.Average(grades), GradesCount: len(grades)}, nil
}

// attendanceOf loads all attendance records of a course.
func (s *Service) attendanceOf(ctx context.Context, courseID string) ([]domain.Attendance, error) {
	return s.records.Find(ctx, bson.M{"courseId": courseID}, mongox.FindOpts{})
}
