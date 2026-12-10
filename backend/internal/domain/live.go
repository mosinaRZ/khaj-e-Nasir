package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// BanRecord blocks a user from live sessions (and exams) for a period or a
// number of sessions.
type BanRecord struct {
	mongox.Base     `bson:",inline"`
	UserID          string     `bson:"userId" json:"userId"`
	CourseID        string     `bson:"courseId,omitempty" json:"courseId,omitempty"`
	Scope           string     `bson:"scope" json:"scope"` // live | exam | all
	From            time.Time  `bson:"from" json:"from"`
	Until           *time.Time `bson:"until,omitempty" json:"until,omitempty"`
	SessionsLeft    *int       `bson:"sessionsLeft,omitempty" json:"sessionsLeft,omitempty"`
	CountedSessions []string   `bson:"countedSessions,omitempty" json:"countedSessions,omitempty"`
	Reason          string     `bson:"reason,omitempty" json:"reason,omitempty"`
	By              string     `bson:"by" json:"by"`
	RevokedAt       *time.Time `bson:"revokedAt,omitempty" json:"revokedAt,omitempty"`
}

// LiveJoinLog records a participant joining or leaving a live room.
type LiveJoinLog struct {
	mongox.Base `bson:",inline"`
	SessionID   string    `bson:"sessionId" json:"sessionId"`
	UserID      string    `bson:"userId" json:"userId"`
	Event       string    `bson:"event" json:"event"` // joined | left
	At          time.Time `bson:"at" json:"at"`
}

// Recording statuses.
const (
	RecRecording = "recording"
	RecReady     = "ready"
	RecFailed    = "failed"
	RecPurged    = "purged"
)

// Recording is the metadata of a recorded live session.
type Recording struct {
	mongox.Base `bson:",inline"`
	SessionID   string     `bson:"sessionId" json:"sessionId"`
	CourseID    string     `bson:"courseId" json:"courseId"`
	EgressID    string     `bson:"egressId,omitempty" json:"egressId,omitempty"`
	FilePath    string     `bson:"filePath,omitempty" json:"-"`
	Size        int64      `bson:"size" json:"size"`
	DurationSec int64      `bson:"durationSec" json:"durationSec"`
	Status      string     `bson:"status" json:"status"`
	StartedAt   *time.Time `bson:"startedAt,omitempty" json:"startedAt,omitempty"`
	EndedAt     *time.Time `bson:"endedAt,omitempty" json:"endedAt,omitempty"`
	PurgedAt    *time.Time `bson:"purgedAt,omitempty" json:"purgedAt,omitempty"`
}
