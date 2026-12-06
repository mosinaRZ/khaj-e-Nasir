package domain

import "khajenasir-man/internal/platform/mongox"

// AuditLog is an immutable record of a sensitive action.
type AuditLog struct {
	mongox.Base    `bson:",inline"`
	ActorID        string         `bson:"actorId,omitempty" json:"actorId,omitempty"`
	ImpersonatorID string         `bson:"impersonatorId,omitempty" json:"impersonatorId,omitempty"`
	Action         string         `bson:"action" json:"action"`
	Entity         string         `bson:"entity" json:"entity"`
	EntityID       string         `bson:"entityId,omitempty" json:"entityId,omitempty"`
	Before         any            `bson:"before,omitempty" json:"before,omitempty"`
	After          any            `bson:"after,omitempty" json:"after,omitempty"`
	IP             string         `bson:"ip,omitempty" json:"ip,omitempty"`
	SessionID      string         `bson:"sessionId,omitempty" json:"sessionId,omitempty"`
	RequestID      string         `bson:"requestId,omitempty" json:"requestId,omitempty"`
	Meta           map[string]any `bson:"meta,omitempty" json:"meta,omitempty"`
}
