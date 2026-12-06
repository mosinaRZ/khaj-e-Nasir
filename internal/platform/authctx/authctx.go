// Package authctx carries the authenticated principal, request metadata and
// authorization contracts through context.Context. It has no dependencies on
// other application packages so every layer may import it.
package authctx

import "context"

// Principal is the authenticated caller of a request.
type Principal struct {
	UserID         string
	SessionID      string
	ImpersonatorID string
}

// Target identifies what a permission check applies to.
// Kind is one of "org", "course" or "person".
type Target struct {
	Kind string
	ID   string
}

// Org returns the organisation-wide target.
func Org() Target { return Target{Kind: "org"} }

// Course returns a course-scoped target.
func Course(id string) Target { return Target{Kind: "course", ID: id} }

// Person returns a person-scoped target (a student's or user's own data).
func Person(id string) Target { return Target{Kind: "person", ID: id} }

// Authorizer decides whether a user holds a permission for a target.
type Authorizer interface {
	Can(ctx context.Context, userID, perm string, t Target) (bool, error)
}

// Hierarchy decides whether one user may administer or act as another. It
// closes the privilege-escalation gap that a plain permission check leaves:
// holding users.update must not allow changing the account of someone who is
// more privileged than you.
type Hierarchy interface {
	// CanManageUser returns a Forbidden error unless actorID may modify,
	// (de)activate or otherwise administer the account targetID.
	CanManageUser(ctx context.Context, actorID, targetID string) error
	// CanImpersonate returns a Forbidden error unless actorID may act as targetID.
	CanImpersonate(ctx context.Context, actorID, targetID string) error
}

// RequestMeta describes the transport-level context of a request.
type RequestMeta struct {
	RequestID  string
	IP         string
	UserAgent  string
	AppVersion string
	Platform   string
}

type ctxKey int

const (
	principalKey ctxKey = iota
	metaKey
)

// WithPrincipal stores the principal in ctx.
func WithPrincipal(ctx context.Context, p Principal) context.Context {
	return context.WithValue(ctx, principalKey, p)
}

// PrincipalFrom returns the principal stored in ctx, if any.
func PrincipalFrom(ctx context.Context) (Principal, bool) {
	p, ok := ctx.Value(principalKey).(Principal)
	return p, ok
}

// WithMeta stores request metadata in ctx.
func WithMeta(ctx context.Context, m RequestMeta) context.Context {
	return context.WithValue(ctx, metaKey, m)
}

// MetaFrom returns request metadata stored in ctx (zero value if absent).
func MetaFrom(ctx context.Context) RequestMeta {
	m, _ := ctx.Value(metaKey).(RequestMeta)
	return m
}
