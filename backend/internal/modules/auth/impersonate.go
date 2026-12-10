package auth

import (
	"context"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/secure"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
)

// Impersonate issues a short-lived access token that acts as another user.
// No refresh token is issued and the action is audited with both identities.
//
// Two rules keep it from becoming a way around the permission model: the
// caller must be allowed to act as that particular user (the account
// hierarchy, see authctx.Hierarchy: nobody can act as the head, and nobody can
// act as somebody holding permissions they lack), and a token that is itself
// an impersonation can never start another one.
func (s *Service) Impersonate(ctx context.Context, byUserID, targetID string) (*TokenPair, error) {
	if byUserID == targetID {
		return nil, apperr.BadRequest("cannot impersonate yourself")
	}
	if p, ok := authctx.PrincipalFrom(ctx); ok && p.ImpersonatorID != "" {
		return nil, apperr.Forbidden("an impersonation session cannot start another impersonation").WithCode("impersonation_chain")
	}
	if s.hier == nil {
		return nil, apperr.Forbidden("impersonation is not available")
	}
	if err := s.hier.CanImpersonate(ctx, byUserID, targetID); err != nil {
		return nil, err
	}
	target, err := s.users.Get(ctx, targetID)
	if err != nil {
		return nil, err
	}
	if target.Status != domain.UserActive {
		return nil, apperr.Conflict("the target account is not active")
	}
	meta := authctx.MetaFrom(ctx)
	now := timex.Now()
	sess := &domain.AuthSession{UserID: target.ID, DeviceName: "impersonation by " + byUserID, Platform: platformImpersonation,
		IP: meta.IP, LastSeenAt: now, RefreshHash: secure.RandomToken(32),
		RefreshExpiresAt: now.Add(s.opts.ImpersonateTTL)}
	sess.ID = newSessionID()
	if err := s.sessions.Insert(ctx, sess); err != nil {
		return nil, err
	}
	access, err := s.signAccess(target.ID, sess.ID, byUserID, s.opts.ImpersonateTTL)
	if err != nil {
		return nil, err
	}
	s.audit.RecordMeta(ctx, "auth.impersonate", "user", target.ID, map[string]any{"by": byUserID})
	return &TokenPair{AccessToken: access, ExpiresIn: int(s.opts.ImpersonateTTL.Seconds()),
		SessionID: sess.ID, UserID: target.ID, UserKind: string(target.Kind)}, nil
}
