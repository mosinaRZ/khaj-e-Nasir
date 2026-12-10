// Package overview builds the "my classes" read model: for each course the
// teacher, progress (which session we are at, how many were held online or
// in person), the current/next/last session and the student's attendance.
package overview

import (
	"context"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/attendance"
	"khajenasir-man/internal/modules/sessions"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
)

// Sources are the data providers of the overview.
type Sources struct {
	Users interface {
		Subjects(ctx context.Context, userID string) ([]string, error)
		DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
	}
	Courses interface {
		Get(ctx context.Context, id string) (*domain.Course, error)
		CourseIDsOf(ctx context.Context, personIDs []string) ([]string, error)
		TeachingCourseIDs(ctx context.Context, userID string) ([]string, error)
	}
	Sessions   *sessions.Service
	Attendance *attendance.Service
}

// Service builds course cards.
type Service struct{ src Sources }

// NewService creates the overview service.
func NewService(src Sources) *Service { return &Service{src: src} }

// Progress counts a course's sessions by outcome.
type Progress struct {
	Total        int `json:"total"`
	Held         int `json:"held"`
	HeldOnline   int `json:"heldOnline"`
	HeldInPerson int `json:"heldInPerson"`
	Suspended    int `json:"suspended"`
	Cancelled    int `json:"cancelled"`
	NotHeld      int `json:"notHeld"`
	Remaining    int `json:"remaining"`
}

// SessionBrief is a compact session description for lists and cards.
type SessionBrief struct {
	ID           string    `json:"id"`
	Number       int       `json:"number"`
	IsMakeup     bool      `json:"isMakeup"`
	StartsAt     time.Time `json:"startsAt"`
	EndsAt       time.Time `json:"endsAt"`
	Mode         string    `json:"mode"`
	Status       string    `json:"status"`
	Topic        string    `json:"topic,omitempty"`
	RoomID       string    `json:"roomId,omitempty"`
	HolidayTitle string    `json:"holidayTitle,omitempty"`
	HasRecording bool      `json:"hasRecording"`
	Attendance   string    `json:"attendance,omitempty"` // the student's status for this session
}

// CourseCard is the "my classes" entry of one course.
type CourseCard struct {
	Course       domain.Course     `json:"course"`
	TeacherNames []string          `json:"teacherNames"`
	Role         string            `json:"role"` // student | teacher
	Progress     Progress          `json:"progress"`
	Current      *SessionBrief     `json:"current,omitempty"` // "which session are we at now"
	Next         *SessionBrief     `json:"next,omitempty"`
	Last         *SessionBrief     `json:"last,omitempty"`
	Attendance   *attendance.Stats `json:"attendance,omitempty"`
}

// brief converts a session to its compact form.
func brief(s domain.Session, att map[string]string) SessionBrief {
	return SessionBrief{ID: s.ID, Number: s.Number, IsMakeup: s.IsMakeup, StartsAt: s.StartsAt, EndsAt: s.EndsAt, Mode: s.Mode,
		Status: s.Status, Topic: s.Topic, RoomID: s.RoomID, HolidayTitle: s.HolidayTitle, HasRecording: s.RecordingID != "", Attendance: att[s.ID]}
}

// summarize computes progress and the current/next/last sessions.
func summarize(list []domain.Session, now time.Time, att map[string]string) (Progress, *SessionBrief, *SessionBrief, *SessionBrief) {
	var p Progress
	var current, next, last *SessionBrief
	for _, s := range list {
		if !s.IsMakeup && s.Status != domain.SessionCancelled {
			p.Total++
		}
		switch s.Status {
		case domain.SessionHeld:
			p.Held++
			if s.Mode == domain.ModeOnline {
				p.HeldOnline++
			} else {
				p.HeldInPerson++
			}
			b := brief(s, att)
			last = &b
		case domain.SessionSuspended:
			p.Suspended++
		case domain.SessionCancelled:
			p.Cancelled++
		case domain.SessionNotHeld:
			p.NotHeld++
		case domain.SessionInProgress:
			b := brief(s, att)
			current = &b
		case domain.SessionPlanned:
			b := brief(s, att)
			switch {
			case !now.Before(s.StartsAt) && now.Before(s.EndsAt) && current == nil:
				current = &b
			case s.StartsAt.After(now):
				p.Remaining++
				if next == nil {
					next = &b
				}
			}
		}
	}
	return p, current, next, last
}

// Card builds the course card for a viewer. student (optional) selects whose
// attendance to include.
func (s *Service) Card(ctx context.Context, courseID, student, role string) (*CourseCard, []domain.Session, error) {
	c, err := s.src.Courses.Get(ctx, courseID)
	if err != nil {
		return nil, nil, err
	}
	list, err := s.src.Sessions.ListByCourse(ctx, courseID, sessions.ListFilter{})
	if err != nil {
		return nil, nil, err
	}
	att := map[string]string{}
	card := &CourseCard{Course: *c, Role: role, TeacherNames: []string{}}
	if student != "" {
		st, recs, err := s.src.Attendance.StudentStats(ctx, student, courseID)
		if err != nil {
			return nil, nil, err
		}
		card.Attendance = st
		for _, r := range recs {
			att[r.SessionID] = r.Status
		}
	}
	card.Progress, card.Current, card.Next, card.Last = summarize(list, timex.Now(), att)
	names, _ := s.src.Users.DisplayNames(ctx, c.TeacherIDs)
	for _, id := range c.TeacherIDs {
		card.TeacherNames = append(card.TeacherNames, names[id])
	}
	return card, list, nil
}

// MyCourses returns the cards of the user's courses: as a student/guardian
// (all subjects, or just one) and, without a student filter, courses taught.
func (s *Service) MyCourses(ctx context.Context, userID, student string) ([]CourseCard, error) {
	subjects, err := s.src.Users.Subjects(ctx, userID)
	if err != nil {
		return nil, err
	}
	people := subjects
	if student != "" {
		if !contains(subjects, student) {
			return nil, apperr.Forbidden("you may only view your own or your children's classes")
		}
		people = []string{student}
	}
	out := []CourseCard{}
	studentCourses, err := s.src.Courses.CourseIDsOf(ctx, people)
	if err != nil {
		return nil, err
	}
	for _, cid := range studentCourses {
		who := student
		if who == "" {
			who = userID
		}
		card, _, err := s.Card(ctx, cid, who, "student")
		if err != nil {
			return nil, err
		}
		out = append(out, *card)
	}
	if student == "" {
		teaching, err := s.src.Courses.TeachingCourseIDs(ctx, userID)
		if err != nil {
			return nil, err
		}
		for _, cid := range teaching {
			card, _, err := s.Card(ctx, cid, "", "teacher")
			if err != nil {
				return nil, err
			}
			out = append(out, *card)
		}
	}
	return out, nil
}

// SessionList converts sessions to briefs with the student's attendance.
func SessionList(list []domain.Session, att map[string]string) []SessionBrief {
	out := make([]SessionBrief, 0, len(list))
	for _, s := range list {
		out = append(out, brief(s, att))
	}
	return out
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
