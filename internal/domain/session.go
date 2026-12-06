package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// Session statuses (see the specification's state machine).
const (
	SessionPlanned    = "planned"
	SessionInProgress = "in_progress"
	SessionHeld       = "held"
	SessionSuspended  = "suspended"
	SessionCancelled  = "cancelled"
	SessionNotHeld    = "not_held"
)

// Fault values for sessions that were not held.
const (
	FaultTeacher   = "teacher"
	FaultInstitute = "institute"
)

// Session is one meeting of a course.
type Session struct {
	mongox.Base  `bson:",inline"`
	CourseID     string     `bson:"courseId" json:"courseId"`
	PatternID    string     `bson:"patternId,omitempty" json:"patternId,omitempty"`
	Number       int        `bson:"number" json:"number"`
	IsMakeup     bool       `bson:"isMakeup" json:"isMakeup"`
	MakeupOf     string     `bson:"makeupOf,omitempty" json:"makeupOf,omitempty"`
	StartsAt     time.Time  `bson:"startsAt" json:"startsAt"`
	EndsAt       time.Time  `bson:"endsAt" json:"endsAt"`
	Mode         string     `bson:"mode" json:"mode"`
	RoomID       string     `bson:"roomId,omitempty" json:"roomId,omitempty"`
	TeacherID    string     `bson:"teacherId,omitempty" json:"teacherId,omitempty"`
	Topic        string     `bson:"topic,omitempty" json:"topic,omitempty"`
	Status       string     `bson:"status" json:"status"`
	StatusReason string     `bson:"statusReason,omitempty" json:"statusReason,omitempty"`
	Fault        string     `bson:"fault,omitempty" json:"fault,omitempty"`
	HolidayTitle string     `bson:"holidayTitle,omitempty" json:"holidayTitle,omitempty"`
	LiveRoom     string     `bson:"liveRoom,omitempty" json:"liveRoom,omitempty"`
	RecordingID  string     `bson:"recordingId,omitempty" json:"recordingId,omitempty"`
	HeldAt       *time.Time `bson:"heldAt,omitempty" json:"heldAt,omitempty"`
}

// Attendance statuses.
const (
	AttPresent = "present"
	AttLate    = "late"
	AttAbsent  = "absent"
)

// Attendance is one student's attendance record for one session.
type Attendance struct {
	mongox.Base    `bson:",inline"`
	SessionID      string    `bson:"sessionId" json:"sessionId"`
	CourseID       string    `bson:"courseId" json:"courseId"`
	StudentID      string    `bson:"studentId" json:"studentId"`
	Status         string    `bson:"status" json:"status"`
	DelayMinutes   int       `bson:"delayMinutes" json:"delayMinutes"`
	Reason         string    `bson:"reason,omitempty" json:"reason,omitempty"`
	Excused        bool      `bson:"excused" json:"excused"`
	RecordedBy     string    `bson:"recordedBy" json:"recordedBy"`
	RecordedAt     time.Time `bson:"recordedAt" json:"recordedAt"`
	ClientTime     time.Time `bson:"clientTime,omitempty" json:"clientTime,omitempty"`
	IdempotencyKey string    `bson:"idempotencyKey,omitempty" json:"-"`
}

// AbsenceNotice is an announcement "I will be absent at this session".
type AbsenceNotice struct {
	mongox.Base `bson:",inline"`
	SessionID   string `bson:"sessionId" json:"sessionId"`
	CourseID    string `bson:"courseId" json:"courseId"`
	StudentID   string `bson:"studentId" json:"studentId"`
	Reason      string `bson:"reason,omitempty" json:"reason,omitempty"`
	NotedBy     string `bson:"notedBy" json:"notedBy"`
}
