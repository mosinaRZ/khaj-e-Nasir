package domain

import "khajenasir-man/internal/platform/mongox"

// Course statuses.
const (
	CourseDraft    = "draft"
	CourseActive   = "active"
	CourseArchived = "archived"
)

// Course is a class offering taught to a group of students.
type Course struct {
	mongox.Base   `bson:",inline"`
	Name          string   `bson:"name" json:"name"`
	Titles        []string `bson:"titles,omitempty" json:"titles,omitempty"`
	TermID        string   `bson:"termId,omitempty" json:"termId,omitempty"`
	TeacherIDs    []string `bson:"teacherIds" json:"teacherIds"`
	MonitorIDs    []string `bson:"monitorIds" json:"monitorIds"`
	Description   string   `bson:"description,omitempty" json:"description,omitempty"`
	Routine       string   `bson:"routine,omitempty" json:"routine,omitempty"`
	DefaultRoomID string   `bson:"defaultRoomId,omitempty" json:"defaultRoomId,omitempty"`
	Capacity      int      `bson:"capacity" json:"capacity"`
	Status        string   `bson:"status" json:"status"`
	DefaultFee    int64    `bson:"defaultFee" json:"defaultFee"`
}

// Session modes.
const (
	ModeInPerson = "inperson"
	ModeOnline   = "online"
)

// SchedulePattern is a recurring weekly slot used to generate sessions.
type SchedulePattern struct {
	mongox.Base `bson:",inline"`
	CourseID    string `bson:"courseId" json:"courseId"`
	Weekdays    []int  `bson:"weekdays" json:"weekdays"` // time.Weekday values (Sunday=0)
	StartClock  string `bson:"startClock" json:"startClock"`
	EndClock    string `bson:"endClock" json:"endClock"`
	RoomID      string `bson:"roomId,omitempty" json:"roomId,omitempty"`
	TeacherID   string `bson:"teacherId,omitempty" json:"teacherId,omitempty"`
	Mode        string `bson:"mode" json:"mode"`
	FromDate    string `bson:"fromDate" json:"fromDate"` // YYYY-MM-DD (Gregorian)
	ToDate      string `bson:"toDate" json:"toDate"`
	Active      bool   `bson:"active" json:"active"`
}

// Enrollment statuses.
const (
	EnrollActive    = "active"
	EnrollWithdrawn = "withdrawn"
)

// Enrollment makes a student a member of a course.
type Enrollment struct {
	mongox.Base `bson:",inline"`
	CourseID    string `bson:"courseId" json:"courseId"`
	StudentID   string `bson:"studentId" json:"studentId"`
	Status      string `bson:"status" json:"status"`
}
