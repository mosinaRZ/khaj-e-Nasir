package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// Score sources.
const (
	ScoreManual = "manual"
	ScoreAuto   = "auto"
)

// ScoreEntry is one append-only line of a student's score ledger.
type ScoreEntry struct {
	mongox.Base `bson:",inline"`
	StudentID   string  `bson:"studentId" json:"studentId"`
	Points      int     `bson:"points" json:"points"`
	Source      string  `bson:"source" json:"source"`
	RuleKey     string  `bson:"ruleKey,omitempty" json:"ruleKey,omitempty"`
	Reason      string  `bson:"reason,omitempty" json:"reason,omitempty"`
	GivenBy     string  `bson:"givenBy,omitempty" json:"givenBy,omitempty"`
	CourseID    string  `bson:"courseId,omitempty" json:"courseId,omitempty"`
	SessionID   string  `bson:"sessionId,omitempty" json:"sessionId,omitempty"`
	RefKey      string  `bson:"refKey,omitempty" json:"refKey,omitempty"`
	Multiplier  float64 `bson:"multiplier" json:"multiplier"`
	EventID     string  `bson:"eventId,omitempty" json:"eventId,omitempty"`
	ReversalOf  string  `bson:"reversalOf,omitempty" json:"reversalOf,omitempty"`
}

// ScoringRule defines the points of an automatic scoring rule.
type ScoringRule struct {
	mongox.Base `bson:",inline"`
	Key         string `bson:"key" json:"key"`
	Name        string `bson:"name" json:"name"`
	Points      int    `bson:"points" json:"points"`
	Enabled     bool   `bson:"enabled" json:"enabled"`
}

// Automatic scoring rule keys.
const (
	RulePresent        = "attendance.present"
	RuleLate           = "attendance.late"
	RuleAbsent         = "attendance.absent"
	RuleAbsentExcused  = "attendance.absent_excused"
	RuleStreak5        = "attendance.streak5"
	RuleFullWeek       = "attendance.full_week"
	RuleAssignmentDone = "assignment.done"
	RuleAssignmentMiss = "assignment.missing"
)

// ScoreEvent is a time-boxed multiplier (e.g. "double points week").
type ScoreEvent struct {
	mongox.Base `bson:",inline"`
	Name        string    `bson:"name" json:"name"`
	Multiplier  float64   `bson:"multiplier" json:"multiplier"`
	From        time.Time `bson:"from" json:"from"`
	To          time.Time `bson:"to" json:"to"`
	CourseID    string    `bson:"courseId,omitempty" json:"courseId,omitempty"`
	AppliesTo   string    `bson:"appliesTo" json:"appliesTo"` // positive | all
	Active      bool      `bson:"active" json:"active"`
}
