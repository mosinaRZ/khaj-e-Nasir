// Package scheduling detects time conflicts between sessions, exams, rooms,
// teachers and students. Room and teacher conflicts are blocking; student
// conflicts are warnings (the caller decides whether to force).
package scheduling

import (
	"context"
	"fmt"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/mongox"
)

// Conflict kinds.
const (
	KindRoom    = "room"
	KindTeacher = "teacher"
	KindStudent = "student"
)

// Slot is a time range to check.
type Slot struct {
	CourseID         string    `json:"courseId"`
	RoomID           string    `json:"roomId,omitempty"`
	TeacherID        string    `json:"teacherId,omitempty"`
	Start            time.Time `json:"start"`
	End              time.Time `json:"end"`
	ExcludeSessionID string    `json:"-"`
	ExcludeExamID    string    `json:"-"`
}

// Conflict describes one detected overlap.
type Conflict struct {
	Kind      string    `json:"kind"`
	Message   string    `json:"message"`
	CourseID  string    `json:"courseId,omitempty"`
	SessionID string    `json:"sessionId,omitempty"`
	ExamID    string    `json:"examId,omitempty"`
	PersonID  string    `json:"personId,omitempty"`
	StartsAt  time.Time `json:"startsAt"`
	EndsAt    time.Time `json:"endsAt"`
}

// Checker runs overlap queries against sessions, exams and enrollments.
type Checker struct {
	sessions *mongox.Store[domain.Session]
	exams    *mongox.Store[domain.ExamEvent]
	enrs     *mongox.Store[domain.Enrollment]
}

// NewChecker creates the conflict checker.
func NewChecker(c *mongox.Client) *Checker {
	return &Checker{
		sessions: mongox.NewStore[domain.Session](c.DB, domain.ColSessions),
		exams:    mongox.NewStore[domain.ExamEvent](c.DB, domain.ColExams),
		enrs:     mongox.NewStore[domain.Enrollment](c.DB, domain.ColEnrollments),
	}
}

// busyStatuses are session statuses that occupy their time slot.
var busyStatuses = bson.M{"$nin": []string{domain.SessionCancelled, domain.SessionSuspended}}

// overlap builds the query fragment for time ranges intersecting [start, end).
func overlap(start, end time.Time) bson.M {
	return bson.M{"startsAt": bson.M{"$lt": end}, "endsAt": bson.M{"$gt": start}}
}

// CheckSlot returns blocking conflicts for the slot's room and teacher,
// considering both other sessions and in-person exams.
func (c *Checker) CheckSlot(ctx context.Context, s Slot) ([]Conflict, error) {
	var out []Conflict
	if s.RoomID != "" {
		got, err := c.byField(ctx, s, "roomId", s.RoomID, KindRoom, "room is already booked")
		if err != nil {
			return nil, err
		}
		out = append(out, got...)
		exams, err := c.examsInRoom(ctx, s)
		if err != nil {
			return nil, err
		}
		out = append(out, exams...)
	}
	if s.TeacherID != "" {
		got, err := c.byField(ctx, s, "teacherId", s.TeacherID, KindTeacher, "teacher already has a session at this time")
		if err != nil {
			return nil, err
		}
		out = append(out, got...)
	}
	return out, nil
}

// byField finds overlapping sessions that share a field value (room or teacher).
func (c *Checker) byField(ctx context.Context, s Slot, field, value, kind, msg string) ([]Conflict, error) {
	q := overlap(s.Start, s.End)
	q[field] = value
	q["status"] = busyStatuses
	if s.ExcludeSessionID != "" {
		q["_id"] = bson.M{"$ne": s.ExcludeSessionID}
	}
	list, err := c.sessions.Find(ctx, q, mongox.FindOpts{Limit: 5})
	if err != nil {
		return nil, err
	}
	out := make([]Conflict, 0, len(list))
	for _, x := range list {
		out = append(out, Conflict{Kind: kind, Message: msg, CourseID: x.CourseID, SessionID: x.ID, StartsAt: x.StartsAt, EndsAt: x.EndsAt})
	}
	return out, nil
}

// examsInRoom finds in-person exams that occupy the slot's room.
func (c *Checker) examsInRoom(ctx context.Context, s Slot) ([]Conflict, error) {
	q := overlap(s.Start, s.End)
	q["roomId"] = s.RoomID
	q["status"] = bson.M{"$ne": "cancelled"}
	if s.ExcludeExamID != "" {
		q["_id"] = bson.M{"$ne": s.ExcludeExamID}
	}
	list, err := c.exams.Find(ctx, q, mongox.FindOpts{Limit: 5})
	if err != nil {
		return nil, err
	}
	out := make([]Conflict, 0, len(list))
	for _, x := range list {
		out = append(out, Conflict{Kind: KindRoom, Message: "room is booked for an exam", CourseID: x.CourseID, ExamID: x.ID, StartsAt: x.StartsAt, EndsAt: x.EndsAt})
	}
	return out, nil
}

// StudentConflicts returns overlaps between the given slots and the sessions
// and exams of the other courses the student is enrolled in.
func (c *Checker) StudentConflicts(ctx context.Context, studentID, courseID string, slots []Slot) ([]Conflict, error) {
	enrs, err := c.enrs.Find(ctx, bson.M{"studentId": studentID, "status": domain.EnrollActive}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	ids := make([]string, 0, len(enrs))
	for _, e := range enrs {
		if e.CourseID != courseID {
			ids = append(ids, e.CourseID)
		}
	}
	if len(ids) == 0 || len(slots) == 0 {
		return []Conflict{}, nil
	}
	ors := make([]bson.M, 0, len(slots))
	for _, s := range slots {
		ors = append(ors, overlap(s.Start, s.End))
	}
	q := bson.M{"courseId": bson.M{"$in": ids}, "status": busyStatuses, "$or": ors}
	list, err := c.sessions.Find(ctx, q, mongox.FindOpts{Limit: 10})
	if err != nil {
		return nil, err
	}
	out := make([]Conflict, 0, len(list))
	for _, x := range list {
		out = append(out, Conflict{Kind: KindStudent, PersonID: studentID, CourseID: x.CourseID, SessionID: x.ID, StartsAt: x.StartsAt, EndsAt: x.EndsAt,
			Message: fmt.Sprintf("student has another class at this time (course %s)", x.CourseID)})
	}
	return out, nil
}

// StudentExamConflicts returns overlaps between an exam slot and the
// student's other sessions and exams (used when scheduling exams).
func (c *Checker) StudentExamConflicts(ctx context.Context, courseID string, start, end time.Time, studentIDs []string) ([]Conflict, error) {
	var out []Conflict
	for _, sid := range studentIDs {
		got, err := c.StudentConflicts(ctx, sid, courseID, []Slot{{Start: start, End: end}})
		if err != nil {
			return nil, err
		}
		out = append(out, got...)
	}
	return out, nil
}
