package httpx

import (
	"context"
	"testing"

	"khajenasir-man/internal/platform/authctx"
)

// fakeAuthorizer allows exactly the listed permissions.
type fakeAuthorizer map[string]bool

// Can implements authctx.Authorizer.
func (f fakeAuthorizer) Can(_ context.Context, _ string, perm string, _ authctx.Target) (bool, error) {
	return f[perm], nil
}

// TestRequire checks authentication and permission failures.
func TestRequire(t *testing.T) {
	a := fakeAuthorizer{"a.read": true}
	if err := Require(context.Background(), a, "a.read", authctx.Org()); err == nil {
		t.Error("a request without principal must be rejected")
	}
	ctx := authctx.WithPrincipal(context.Background(), authctx.Principal{UserID: "u1"})
	if err := Require(ctx, a, "a.read", authctx.Org()); err != nil {
		t.Errorf("allowed permission rejected: %v", err)
	}
	if err := Require(ctx, a, "a.write", authctx.Org()); err == nil {
		t.Error("missing permission accepted")
	}
	if !Allowed(ctx, a, "a.read", authctx.Org()) || Allowed(ctx, a, "a.write", authctx.Org()) {
		t.Error("Allowed disagrees with Require")
	}
	if err := RequireAny(ctx, a, []string{"x", "a.read"}, authctx.Org()); err != nil {
		t.Errorf("RequireAny should pass: %v", err)
	}
	if err := RequireAny(ctx, a, []string{"x", "y"}, authctx.Org()); err == nil {
		t.Error("RequireAny should fail")
	}
}
