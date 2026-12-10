package events

import "time"

// Event topics published by feature modules.
const (
	TopicAttendanceRecorded = "attendance.recorded"
	TopicSessionChanged     = "session.changed"
	TopicCourseSessions     = "course.sessions.changed"
	TopicGradeRecorded      = "grade.recorded"
	TopicUserCreated        = "user.created"
)

// AttendanceRecorded is published after an attendance record is created or changed.
type AttendanceRecorded struct {
	SessionID    string
	CourseID     string
	StudentID    string
	Status       string // present | late | absent
	PrevStatus   string // empty when the record is new
	DelayMinutes int
	Excused      bool // the absence was announced beforehand
	SessionStart time.Time
	Actor        string
}

// SessionChanged is published when a session's status, time or room changes.
type SessionChanged struct {
	SessionID string
	CourseID  string
	OldStatus string
	NewStatus string
	Reason    string
	Notify    bool // members should be notified (SMS + in-app)
}

// CourseSessionsChanged is published when a course's session set changed
// (generation, cancellation, makeup) so derived data can be recomputed.
type CourseSessionsChanged struct{ CourseID string }

// GradeRecorded is published after a grade entry is created or updated.
type GradeRecorded struct {
	GradeID      string
	CourseID     string
	StudentID    string
	Kind         string
	AssignmentID string
	Delivered    *bool
	Actor        string
}

// UserCreated is published after a user is created.
type UserCreated struct {
	UserID string
	Kind   string
}

// TopicUserDeactivated is published when an account is deactivated.
const TopicUserDeactivated = "user.deactivated"

// UserDeactivated is published after a user is deactivated (sessions must be revoked).
type UserDeactivated struct{ UserID string }

// TopicUserPhoneChanged is published when the phone number of an account was
// changed by an administrator (the sessions of the old number must end).
const TopicUserPhoneChanged = "user.phone_changed"

// UserPhoneChanged is published after the phone number of a user changed.
type UserPhoneChanged struct{ UserID string }
