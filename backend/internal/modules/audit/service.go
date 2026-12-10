// Package audit records an immutable trail of sensitive actions
// (permission changes, grades, finance, bans, impersonation, ...).
package audit

import (
	"context"
	"log/slog"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/mongox"
)

// Service writes and queries audit logs.
type Service struct {
	logs *mongox.Store[domain.AuditLog]
}

// Filter narrows audit log queries.
type Filter struct {
	ActorID  string
	Entity   string
	EntityID string
	Action   string
	From, To time.Time
}

// NewService creates the audit service.
func NewService(c *mongox.Client) *Service {
	return &Service{logs: mongox.NewStore[domain.AuditLog](c.DB, domain.ColAudit)}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	return mongox.EnsureIndexes(ctx, s.logs.Col(),
		mongox.Idx("-createdAt"), mongox.Idx("entity", "entityId", "-createdAt"),
		mongox.Idx("actorId", "-createdAt"), mongox.Idx("action", "-createdAt"))
}

// Record stores an audit entry for the current principal and request. A
// failure to write is logged but never fails the business operation.
func (s *Service) Record(ctx context.Context, action, entity, entityID string, before, after any) {
	s.write(ctx, action, entity, entityID, before, after, nil)
}

// RecordMeta stores an audit entry that carries free-form metadata.
func (s *Service) RecordMeta(ctx context.Context, action, entity, entityID string, meta map[string]any) {
	s.write(ctx, action, entity, entityID, nil, nil, meta)
}

// write builds and inserts the audit document.
func (s *Service) write(ctx context.Context, action, entity, entityID string, before, after any, meta map[string]any) {
	p, _ := authctx.PrincipalFrom(ctx)
	m := authctx.MetaFrom(ctx)
	entry := &domain.AuditLog{
		ActorID: p.UserID, ImpersonatorID: p.ImpersonatorID, Action: action,
		Entity: entity, EntityID: entityID, Before: before, After: after,
		IP: m.IP, SessionID: p.SessionID, RequestID: m.RequestID, Meta: meta,
	}
	if err := s.logs.Insert(context.WithoutCancel(ctx), entry); err != nil {
		slog.Error("audit write failed", "action", action, "err", err)
	}
}

// List returns a page of audit logs, newest first.
func (s *Service) List(ctx context.Context, f Filter, page, limit int) (*mongox.Page[domain.AuditLog], error) {
	q := bson.M{}
	set := func(k, v string) {
		if v != "" {
			q[k] = v
		}
	}
	set("actorId", f.ActorID)
	set("entity", f.Entity)
	set("entityId", f.EntityID)
	set("action", f.Action)
	if !f.From.IsZero() || !f.To.IsZero() {
		r := bson.M{}
		if !f.From.IsZero() {
			r["$gte"] = f.From
		}
		if !f.To.IsZero() {
			r["$lt"] = f.To
		}
		q["createdAt"] = r
	}
	return s.logs.FindPage(ctx, q, bson.D{{Key: "createdAt", Value: -1}}, page, limit)
}
