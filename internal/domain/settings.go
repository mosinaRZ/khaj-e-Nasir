package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// Room is a physical room or classroom of the institute.
type Room struct {
	mongox.Base `bson:",inline"`
	Name        string   `bson:"name" json:"name"`
	Capacity    int      `bson:"capacity" json:"capacity"`
	Features    []string `bson:"features,omitempty" json:"features,omitempty"`
	Active      bool     `bson:"active" json:"active"`
}

// Term is an academic term used to group courses and reports.
type Term struct {
	mongox.Base `bson:",inline"`
	Name        string    `bson:"name" json:"name"`
	StartsAt    time.Time `bson:"startsAt" json:"startsAt"`
	EndsAt      time.Time `bson:"endsAt" json:"endsAt"`
	Current     bool      `bson:"current" json:"current"`
}

// Holiday is an official or custom non-working day (editable by the head).
type Holiday struct {
	mongox.Base `bson:",inline"`
	Date        string `bson:"date" json:"date"`     // Gregorian YYYY-MM-DD
	Jalali      string `bson:"jalali" json:"jalali"` // Jalali YYYY-MM-DD
	Title       string `bson:"title" json:"title"`
	Lunar       bool   `bson:"lunar" json:"lunar"`
	Note        string `bson:"note,omitempty" json:"note,omitempty"`
}

// ReminderRule describes one exam reminder (offset before the exam).
type ReminderRule struct {
	OffsetMinutes int      `bson:"offsetMinutes" json:"offsetMinutes"`
	Channels      []string `bson:"channels" json:"channels"`     // "app", "sms"
	Recipients    string   `bson:"recipients" json:"recipients"` // students | guardians | both
}

// AppSettings is the singleton settings document (ID "app").
type AppSettings struct {
	mongox.Base            `bson:",inline"`
	LateGraceMinutes       int               `bson:"lateGraceMinutes" json:"lateGraceMinutes"`
	MaxDevices             int               `bson:"maxDevices" json:"maxDevices"`
	AttendanceEditHours    int               `bson:"attendanceEditHours" json:"attendanceEditHours"`
	BulkSMSApproval        bool              `bson:"bulkSmsApproval" json:"bulkSmsApproval"`
	RecordingRetentionDays int               `bson:"recordingRetentionDays" json:"recordingRetentionDays"`
	ExamReminderDefaults   []ReminderRule    `bson:"examReminderDefaults" json:"examReminderDefaults"`
	MinAppVersion          map[string]string `bson:"minAppVersion" json:"minAppVersion"`
	LatestAppVersion       map[string]string `bson:"latestAppVersion" json:"latestAppVersion"`
	UpdateURL              map[string]string `bson:"updateUrl" json:"updateUrl"`
}

// DefaultSettings returns the factory defaults agreed in the specification.
func DefaultSettings() AppSettings {
	s := AppSettings{
		LateGraceMinutes:       15,
		MaxDevices:             3,
		AttendanceEditHours:    48,
		BulkSMSApproval:        true,
		RecordingRetentionDays: 7,
		MinAppVersion:          map[string]string{},
		LatestAppVersion:       map[string]string{},
		UpdateURL:              map[string]string{},
		ExamReminderDefaults: []ReminderRule{
			{OffsetMinutes: 72 * 60, Channels: []string{"app"}, Recipients: "both"},
			{OffsetMinutes: 24 * 60, Channels: []string{"app", "sms"}, Recipients: "both"},
			{OffsetMinutes: 2 * 60, Channels: []string{"app", "sms"}, Recipients: "both"},
		},
	}
	s.ID = "app"
	return s
}
