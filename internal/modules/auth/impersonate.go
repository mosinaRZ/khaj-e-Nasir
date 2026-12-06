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
func (s *Service) Impersonate(ctx context.Context, byUserID, targetID string) (*TokenPair, error) {
	if byUserID == targetID {
		return nil, apperr.BadRequest("cannot impersonate yourself")
	}
	target, err := s.users.Get(ctx, targetID)
	if err != nil {
		return nil, err
	}
	if target.Status != domain.UserActive {
		return nil, apperr.Conflict("the target account is not active")
	}
	meta := authctx.MetaFrom(ctx)
	sess := &domain.AuthSession{UserID: target.ID, DeviceName: "impersonation by " + byUserID, Platform: platformImpersonation,
		IP: meta.IP, LastSeenAt: timex.Now(), RefreshHash: secure.RandomToken(32)}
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
