package auth

import (
	"context"
	"testing"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
)

// allowAll is a hierarchy that permits everything (used to reach later checks).
type allowAll struct{}

// CanManageUser implements authctx.Hierarchy.
func (allowAll) CanManageUser(context.Context, string, string) error { return nil }

// CanImpersonate implements authctx.Hierarchy.
func (allowAll) CanImpersonate(context.Context, string, string) error { return nil }

// TestImpersonationChainIsClosed makes sure an impersonation token cannot start
// another impersonation, even when the hierarchy would allow it.
func TestImpersonationChainIsClosed(t *testing.T) {
	s := &Service{}
	s.SetHierarchy(allowAll{})
	ctx := authctx.WithPrincipal(context.Background(), authctx.Principal{UserID: "target", SessionID: "s", ImpersonatorID: "head"})
	_, err := s.Impersonate(ctx, "target", "someone")
	if !apperr.Is(err, "impersonation_chain") {
		t.Fatalf("expected impersonation_chain, got %v", err)
	}
}
