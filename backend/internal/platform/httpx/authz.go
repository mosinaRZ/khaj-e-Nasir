package httpx

import (
	"context"
	"net/http"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
)

// Require returns a Forbidden error unless the current principal holds perm
// for the target. It is the in-handler counterpart of Route.Perm.
func Require(ctx context.Context, a authctx.Authorizer, perm string, t authctx.Target) error {
	p, ok := authctx.PrincipalFrom(ctx)
	if !ok {
		return apperr.Unauthorized("authentication required")
	}
	allowed, err := a.Can(ctx, p.UserID, perm, t)
	if err != nil {
		return err
	}
	if !allowed {
		return apperr.Forbidden("missing permission " + perm)
	}
	return nil
}

// Allowed reports (without erroring) whether the current principal holds perm.
func Allowed(ctx context.Context, a authctx.Authorizer, perm string, t authctx.Target) bool {
	return Require(ctx, a, perm, t) == nil
}

// RequireAny succeeds when the principal holds at least one of the permissions.
func RequireAny(ctx context.Context, a authctx.Authorizer, perms []string, t authctx.Target) error {
	for _, p := range perms {
		if Allowed(ctx, a, p, t) {
			return nil
		}
	}
	return apperr.Forbidden("missing required permission")
}

// UserID returns the authenticated user's ID or an Unauthorized error.
func UserID(r *http.Request) (string, error) {
	p, ok := authctx.PrincipalFrom(r.Context())
	if !ok {
		return "", apperr.Unauthorized("authentication required")
	}
	return p.UserID, nil
}

// CourseFromPath builds a TargetFunc that targets the course named by a path value.
func CourseFromPath(name string) TargetFunc {
	return func(r *http.Request) (authctx.Target, error) {
		return authctx.Course(r.PathValue(name)), nil
	}
}

// PersonFromPath builds a TargetFunc that targets the person named by a path value.
func PersonFromPath(name string) TargetFunc {
	return func(r *http.Request) (authctx.Target, error) {
		return authctx.Person(r.PathValue(name)), nil
	}
}
