package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// Attachment is a file attached to an assignment, ad or message.
type Attachment struct {
	Name string `bson:"name" json:"name"`
	Path string `bson:"path" json:"path"`
	Size int64  `bson:"size" json:"size"`
}

// Assignment is a homework definition. Students do not submit in the app;
// grading happens in person and results are stored as GradeEntry.
type Assignment struct {
	mongox.Base `bson:",inline"`
	CourseID    string       `bson:"courseId" json:"courseId"`
	Title       string       `bson:"title" json:"title"`
	Description string       `bson:"description,omitempty" json:"description,omitempty"`
	DueAt       *time.Time   `bson:"dueAt,omitempty" json:"dueAt,omitempty"`
	SessionID   string       `bson:"sessionId,omitempty" json:"sessionId,omitempty"`
	Attachments []Attachment `bson:"attachments,omitempty" json:"attachments,omitempty"`
	Status      string       `bson:"status" json:"status"` // published | archived
}

// Grade kinds.
const (
	GradeKindAssignment = "assignment"
	GradeKindExam       = "exam_inperson"
	GradeKindOther      = "other"
)

// GradeEntry is a student's recorded result for an assignment, exam or other item.
type GradeEntry struct {
	mongox.Base  `bson:",inline"`
	CourseID     string  `bson:"courseId" json:"courseId"`
	StudentID    string  `bson:"studentId" json:"studentId"`
	Title        string  `bson:"title" json:"title"`
	Score        float64 `bson:"score" json:"score"`
	MaxScore     float64 `bson:"maxScore" json:"maxScore"`
	Kind         string  `bson:"kind" json:"kind"`
	AssignmentID string  `bson:"assignmentId,omitempty" json:"assignmentId,omitempty"`
	ExamID       string  `bson:"examId,omitempty" json:"examId,omitempty"`
	Delivered    *bool   `bson:"delivered,omitempty" json:"delivered,omitempty"`
	Note         string  `bson:"note,omitempty" json:"note,omitempty"`
	RecordedBy   string  `bson:"recordedBy" json:"recordedBy"`
}

// ExamEvent is an in-person exam with a reminder schedule.
type ExamEvent struct {
	mongox.Base     `bson:",inline"`
	CourseID        string         `bson:"courseId" json:"courseId"`
	Title           string         `bson:"title" json:"title"`
	StartsAt        time.Time      `bson:"startsAt" json:"startsAt"`
	EndsAt          time.Time      `bson:"endsAt" json:"endsAt"`
	DurationMinutes int            `bson:"durationMinutes" json:"durationMinutes"`
	RoomID          string         `bson:"roomId,omitempty" json:"roomId,omitempty"`
	Topics          string         `bson:"topics,omitempty" json:"topics,omitempty"`
	Notes           string         `bson:"notes,omitempty" json:"notes,omitempty"`
	Kind            string         `bson:"kind" json:"kind"`     // inperson | online
	Status          string         `bson:"status" json:"status"` // scheduled | rescheduled | cancelled | done
	Reminders       []ReminderRule `bson:"reminders" json:"reminders"`
}

// ScheduledJob is a persisted timer executed by the jobs worker.
type ScheduledJob struct {
	mongox.Base `bson:",inline"`
	Kind        string         `bson:"kind" json:"kind"`
	Key         string         `bson:"key" json:"key"`
	RunAt       time.Time      `bson:"runAt" json:"runAt"`
	Payload     map[string]any `bson:"payload,omitempty" json:"payload,omitempty"`
	Status      string         `bson:"status" json:"status"` // pending | running | done | failed | cancelled
	Attempts    int            `bson:"attempts" json:"attempts"`
	LastError   string         `bson:"lastError,omitempty" json:"lastError,omitempty"`
	LockedAt    *time.Time     `bson:"lockedAt,omitempty" json:"lockedAt,omitempty"`
}
