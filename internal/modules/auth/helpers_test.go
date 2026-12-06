package auth

import (
	"context"

	"khajenasir-man/internal/platform/authctx"
)

// testCtx returns a context with an ordinary (non-impersonating) principal.
func testCtx() context.Context {
	return authctx.WithPrincipal(context.Background(), authctx.Principal{UserID: "a", SessionID: "s"})
}
