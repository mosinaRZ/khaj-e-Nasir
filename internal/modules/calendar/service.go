// Package calendar builds the unified, Jalali-friendly event feed of a user:
// class sessions, exams, assignment deadlines, installment due dates and
// official holidays. Instants are UTC; clients render them with the Jalali
// calendar (the feed also carries the Jalali date string of each event).
package calendar

import (
	"context"
	"fmt"
	"sort"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/finance"
	"khajenasir-man/internal/pkg/jalali"
	"khajenasir-man/internal/pkg/persian"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
)

// Event types.
const (
	TypeSession     = "session"
	TypeExam        = "exam"
	TypeAssignment  = "assignment_due"
	TypeInstallment = "installment_due"
	TypeHoliday     = "holiday"
)

// Event is one calendar entry.
type Event struct {
	Type      string    `json:"type"`
	Title     string    `json:"title"`
	Start     time.Time `json:"start"`
	End       time.Time `json:"end"`
	Jalali    string    `json:"jalali"`
	CourseID  string    `json:"courseId,omitempty"`
	RefID     string    `json:"refId,omitempty"`
	StudentID string    `json:"studentId,omitempty"`
	Status    string    `json:"status,omitempty"`
	Mode      string    `json:"mode,omitempty"`
	RoomID    string    `json:"roomId,omitempty"`
	AllDay    bool      `json:"allDay,omitempty"`
}

// Sources are the data providers of the calendar.
type Sources struct {
	Users interface {
		Subjects(ctx context.Context, userID string) ([]string, error)
	}
	Courses interface {
		Get(ctx context.Context, id string) (*domain.Course, error)
		CourseIDsOf(ctx context.Context, personIDs []string) ([]string, error)
		TeachingCourseIDs(ctx context.Context, userID string) ([]string, error)
	}
	Sessions interface {
		Between(ctx context.Context, courseIDs []string, from, to time.Time) ([]domain.Session, error)
	}
	Exams interface {
		Between(ctx context.Context, courseIDs []string, from, to time.Time) ([]domain.ExamEvent, error)
	}
	Assignments interface {
		DueBetween(ctx context.Context, courseIDs []string, from, to time.Time) ([]domain.Assignment, error)
	}
	Finance interface {
		InstallmentsDue(ctx context.Context, studentIDs []string, from, to time.Time) ([]finance.OverdueItem, error)
	}
	Holidays interface {
		ListHolidays(ctx context.Context, from, to string) ([]domain.Holiday, error)
	}
}

// Service builds calendar feeds.
type Service struct{ src Sources }

// NewService creates the calendar service.
func NewService(src Sources) *Service { return &Service{src: src} }

// maxRange bounds the requested time range.
const maxRange = 100 * 24 * time.Hour

// Build returns the events of a user between from and to. student (optional)
// narrows the feed to one of the user's subjects (self or a child);
// financeOK tells whether installments of a student may be shown.
func (s *Service) Build(ctx context.Context, userID, student string, from, to time.Time, financeOK func(studentID string) bool) ([]Event, error) {
	if !to.After(from) || to.Sub(from) > maxRange {
		return nil, apperr.Validation("the range must be positive and at most 100 days")
	}
	subjects, err := s.src.Users.Subjects(ctx, userID)
	if err != nil {
		return nil, err
	}
	people := subjects
	if student != "" {
		if !contains(subjects, student) {
			return nil, apperr.Forbidden("you may only view your own or your children's calendar")
		}
		people = []string{student}
	}
	courseIDs, err := s.src.Courses.CourseIDsOf(ctx, people)
	if err != nil {
		return nil, err
	}
	if student == "" {
		teaching, err := s.src.Courses.TeachingCourseIDs(ctx, userID)
		if err != nil {
			return nil, err
		}
		courseIDs = unique(append(courseIDs, teaching...))
	}
	names := s.courseNames(ctx, courseIDs)
	var out []Event
	if out, err = s.addCourseEvents(ctx, out, courseIDs, names, from, to); err != nil {
		return nil, err
	}
	if out, err = s.addFinance(ctx, out, people, from, to, financeOK); err != nil {
		return nil, err
	}
	out, err = s.addHolidays(ctx, out, from, to)
	if err != nil {
		return nil, err
	}
	sort.Slice(out, func(i, j int) bool { return out[i].Start.Before(out[j].Start) })
	return out, nil
}

// courseNames maps course IDs to names (missing courses are skipped).
func (s *Service) courseNames(ctx context.Context, ids []string) map[string]string {
	m := make(map[string]string, len(ids))
	for _, id := range ids {
		if c, err := s.src.Courses.Get(ctx, id); err == nil {
			m[id] = c.Name
		}
	}
	return m
}

// addCourseEvents adds sessions, exams and assignment deadlines.
func (s *Service) addCourseEvents(ctx context.Context, out []Event, courseIDs []string, names map[string]string, from, to time.Time) ([]Event, error) {
	sess, err := s.src.Sessions.Between(ctx, courseIDs, from, to)
	if err != nil {
		return nil, err
	}
	for _, x := range sess {
		out = append(out, Event{Type: TypeSession, Title: fmt.Sprintf("%s - جلسه %s", names[x.CourseID], persian.Digits(fmt.Sprint(x.Number))),
			Start: x.StartsAt, End: x.EndsAt, Jalali: jalali.FromTime(x.StartsAt).String(), CourseID: x.CourseID, RefID: x.ID,
			Status: x.Status, Mode: x.Mode, RoomID: x.RoomID})
	}
	exams, err := s.src.Exams.Between(ctx, courseIDs, from, to)
	if err != nil {
		return nil, err
	}
	for _, x := range exams {
		out = append(out, Event{Type: TypeExam, Title: "آزمون " + x.Title + " - " + names[x.CourseID], Start: x.StartsAt, End: x.EndsAt,
			Jalali: jalali.FromTime(x.StartsAt).String(), CourseID: x.CourseID, RefID: x.ID, Status: x.Status, RoomID: x.RoomID})
	}
	asg, err := s.src.Assignments.DueBetween(ctx, courseIDs, from, to)
	if err != nil {
		return nil, err
	}
	for _, x := range asg {
		out = append(out, Event{Type: TypeAssignment, Title: "مهلت تکلیف: " + x.Title, Start: *x.DueAt, End: *x.DueAt,
			Jalali: jalali.FromTime(*x.DueAt).String(), CourseID: x.CourseID, RefID: x.ID})
	}
	return out, nil
}

// addFinance adds due installments of the students the viewer may see finance for.
func (s *Service) addFinance(ctx context.Context, out []Event, people []string, from, to time.Time, ok func(string) bool) ([]Event, error) {
	allowed := []string{}
	for _, p := range people {
		if ok != nil && ok(p) {
			allowed = append(allowed, p)
		}
	}
	items, err := s.src.Finance.InstallmentsDue(ctx, allowed, from, to)
	if err != nil {
		return nil, err
	}
	for _, it := range items {
		out = append(out, Event{Type: TypeInstallment, Title: "سررسید قسط " + persian.Digits(fmt.Sprint(it.Installment)) + " - " + persian.Money(it.Unpaid) + " ریال",
			Start: it.DueDate, End: it.DueDate, Jalali: jalali.FromTime(it.DueDate).String(), StudentID: it.StudentID, RefID: it.FeeID, AllDay: true})
	}
	return out, nil
}

// addHolidays adds official holidays in the range.
func (s *Service) addHolidays(ctx context.Context, out []Event, from, to time.Time) ([]Event, error) {
	hs, err := s.src.Holidays.ListHolidays(ctx, timex.DateString(timex.TehranDate(from)), timex.DateString(timex.TehranDate(to)))
	if err != nil {
		return nil, err
	}
	for _, h := range hs {
		d, err := timex.ParseDate(h.Date)
		if err != nil {
			continue
		}
		start, _ := timex.CombineTehran(d, "00:00")
		out = append(out, Event{Type: TypeHoliday, Title: h.Title, Start: start, End: start.Add(24 * time.Hour), Jalali: h.Jalali, AllDay: true})
	}
	return out, nil
}

// contains reports whether list holds v.
func contains(list []string, v string) bool {
	for _, x := range list {
		if x == v {
			return true
		}
	}
	return false
}

// unique removes duplicates preserving order.
func unique(in []string) []string {
	seen := map[string]bool{}
	out := make([]string, 0, len(in))
	for _, v := range in {
		if !seen[v] {
			seen[v] = true
			out = append(out, v)
		}
	}
	return out
}
