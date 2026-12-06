package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// Contract types.
const (
	ContractMonthly    = "monthly"
	ContractHourly     = "hourly"
	ContractPerSession = "per_session"
	ContractMixed      = "mixed"
)

// Payroll outcome keys used in StaffContract.Percents.
const (
	OutcomeHeld            = "held"
	OutcomeSuspended       = "suspended"
	OutcomeCancelled       = "cancelled"
	OutcomeNotHeldTeacher  = "not_held_teacher"
	OutcomeNotHeldInstitute = "not_held_institute"
	OutcomeMakeupHeld      = "makeup_held"
)

// StaffContract defines how a staff member is paid (amounts in rials).
type StaffContract struct {
	mongox.Base        `bson:",inline"`
	StaffID            string         `bson:"staffId" json:"staffId"`
	Type               string         `bson:"type" json:"type"`
	MonthlyBase        int64          `bson:"monthlyBase" json:"monthlyBase"`
	HourlyRate         int64          `bson:"hourlyRate" json:"hourlyRate"`
	PerSessionRate     int64          `bson:"perSessionRate" json:"perSessionRate"`
	Percents           map[string]int `bson:"percents" json:"percents"`
	NotHeldDeduction   int64          `bson:"notHeldDeduction" json:"notHeldDeduction"`
	ValidFrom          time.Time      `bson:"validFrom" json:"validFrom"`
	ValidTo            *time.Time     `bson:"validTo,omitempty" json:"validTo,omitempty"`
	Active             bool           `bson:"active" json:"active"`
}

// DefaultPercents returns the agreed default payment percentages.
func DefaultPercents() map[string]int {
	return map[string]int{
		OutcomeHeld: 100, OutcomeSuspended: 0, OutcomeCancelled: 0,
		OutcomeNotHeldTeacher: 0, OutcomeNotHeldInstitute: 100, OutcomeMakeupHeld: 100,
	}
}

// Payroll run statuses.
const (
	RunDraft     = "draft"
	RunInReview  = "in_review"
	RunApproved  = "approved"
	RunFinalized = "finalized"
	RunRejected  = "rejected"
)

// PayrollRun is one monthly payroll computation and approval workflow.
type PayrollRun struct {
	mongox.Base `bson:",inline"`
	Year        int        `bson:"year" json:"year"`   // Jalali year
	Month       int        `bson:"month" json:"month"` // Jalali month
	Status      string     `bson:"status" json:"status"`
	Note        string     `bson:"note,omitempty" json:"note,omitempty"`
	DecidedBy   string     `bson:"decidedBy,omitempty" json:"decidedBy,omitempty"`
	FinalizedAt *time.Time `bson:"finalizedAt,omitempty" json:"finalizedAt,omitempty"`
}

// Payroll line kinds and decisions.
const (
	LineSession    = "session"
	LineBase       = "base"
	LineAdjustment = "adjustment"
	LineDeduction  = "deduction"
	DecPending     = "pending"
	DecApproved    = "approved"
	DecRejected    = "rejected"
	DecEdited      = "edited"
)

// PayrollLine is one computed or manual line of a payroll run.
type PayrollLine struct {
	mongox.Base   `bson:",inline"`
	RunID         string `bson:"runId" json:"runId"`
	StaffID       string `bson:"staffId" json:"staffId"`
	Kind          string `bson:"kind" json:"kind"`
	SessionID     string `bson:"sessionId,omitempty" json:"sessionId,omitempty"`
	SessionStatus string `bson:"sessionStatus,omitempty" json:"sessionStatus,omitempty"`
	Outcome       string `bson:"outcome,omitempty" json:"outcome,omitempty"`
	Percent       int    `bson:"percent" json:"percent"`
	Amount        int64  `bson:"amount" json:"amount"`
	Reason        string `bson:"reason,omitempty" json:"reason,omitempty"`
	AdjustsLineID string `bson:"adjustsLineId,omitempty" json:"adjustsLineId,omitempty"`
	NeedsReview   bool   `bson:"needsReview" json:"needsReview"`
	Decision      string `bson:"decision" json:"decision"`
	DecidedBy     string `bson:"decidedBy,omitempty" json:"decidedBy,omitempty"`
	DecisionNote  string `bson:"decisionNote,omitempty" json:"decisionNote,omitempty"`
	ReviewComment string `bson:"reviewComment,omitempty" json:"reviewComment,omitempty"`
}

// Payslip is the immutable, finalized salary slip of one staff member.
type Payslip struct {
	mongox.Base `bson:",inline"`
	RunID       string        `bson:"runId" json:"runId"`
	StaffID     string        `bson:"staffId" json:"staffId"`
	Number      string        `bson:"number" json:"number"`
	Year        int           `bson:"year" json:"year"`
	Month       int           `bson:"month" json:"month"`
	Lines       []PayrollLine `bson:"lines" json:"lines"`
	Gross       int64         `bson:"gross" json:"gross"`
	Deductions  int64         `bson:"deductions" json:"deductions"`
	Net         int64         `bson:"net" json:"net"`
	FinalizedAt time.Time     `bson:"finalizedAt" json:"finalizedAt"`
	PaidAt      *time.Time    `bson:"paidAt,omitempty" json:"paidAt,omitempty"`
	PaidNote    string        `bson:"paidNote,omitempty" json:"paidNote,omitempty"`
}
