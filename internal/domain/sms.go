package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// SMS categories.
const (
	SMSService = "service"
	SMSPromo   = "promo"
)

// SMS outbox statuses.
const (
	SMSHeld      = "held" // waiting for batch approval
	SMSQueued    = "queued"
	SMSSending   = "sending"
	SMSSent      = "sent"
	SMSFailed    = "failed"
	SMSCancelled = "cancelled"
)

// SMSTemplate is a reusable message body (optionally mapped to a provider pattern).
type SMSTemplate struct {
	mongox.Base        `bson:",inline"`
	Key                string `bson:"key" json:"key"`
	Category           string `bson:"category" json:"category"`
	Body               string `bson:"body" json:"body"`
	ProviderTemplateID string `bson:"providerTemplateId,omitempty" json:"providerTemplateId,omitempty"`
	Active             bool   `bson:"active" json:"active"`
}

// SMSOutbox is one queued message to one recipient.
type SMSOutbox struct {
	mongox.Base       `bson:",inline"`
	To                string            `bson:"to" json:"to"`
	Category          string            `bson:"category" json:"category"`
	TemplateKey       string            `bson:"templateKey,omitempty" json:"templateKey,omitempty"`
	Params            map[string]string `bson:"params,omitempty" json:"params,omitempty"`
	Body              string            `bson:"body" json:"body"`
	Status            string            `bson:"status" json:"status"`
	Attempts          int               `bson:"attempts" json:"attempts"`
	NextAttemptAt     time.Time         `bson:"nextAttemptAt" json:"nextAttemptAt"`
	ProviderMessageID string            `bson:"providerMessageId,omitempty" json:"providerMessageId,omitempty"`
	Error             string            `bson:"error,omitempty" json:"error,omitempty"`
	DedupeKey         string            `bson:"dedupeKey,omitempty" json:"dedupeKey,omitempty"`
	BatchID           string            `bson:"batchId,omitempty" json:"batchId,omitempty"`
	SentAt            *time.Time        `bson:"sentAt,omitempty" json:"sentAt,omitempty"`
}

// SMS batch statuses.
const (
	BatchPending  = "pending_approval"
	BatchApproved = "approved"
	BatchRejected = "rejected"
)

// SMSBatch is a bulk send awaiting (or past) approval.
type SMSBatch struct {
	mongox.Base    `bson:",inline"`
	Title          string `bson:"title" json:"title"`
	Category       string `bson:"category" json:"category"`
	Body           string `bson:"body" json:"body"`
	RecipientCount int    `bson:"recipientCount" json:"recipientCount"`
	Status         string `bson:"status" json:"status"`
	DecidedBy      string `bson:"decidedBy,omitempty" json:"decidedBy,omitempty"`
}

// SMSOptOut marks a phone number that declined promotional SMS.
type SMSOptOut struct {
	mongox.Base `bson:",inline"`
	Phone       string `bson:"phone" json:"phone"`
}
