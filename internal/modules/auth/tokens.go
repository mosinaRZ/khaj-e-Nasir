package auth

import (
	"context"
	"log/slog"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/jwtx"
	"khajenasir-man/internal/pkg/secure"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
)

// validCacheTTL is how long a verified session is trusted without a DB lookup.
const validCacheTTL = 10 * time.Second

// validCachePruneAt is the cache size above which expired entries are removed.
const validCachePruneAt = 1024

// pruneValid deletes cache entries whose trust period has ended.
func pruneValid(m map[string]validEntry, now time.Time) {
	for id, e := range m {
		if !now.Before(e.until) {
			delete(m, id)
		}
	}
}

// TokenPair is returned by every successful login or refresh.
type TokenPair struct {
	AccessToken  string `json:"accessToken"`
	RefreshToken string `json:"refreshToken,omitempty"`
	ExpiresIn    int    `json:"expiresIn"`
	SessionID    string `json:"sessionId"`
	UserID       string `json:"userId"`
	UserKind     string `json:"userKind"`
}

// signAccess creates a short-lived access token for a session.
func (s *Service) signAccess(userID, sessionID, impersonator string, ttl time.Duration) (string, error) {
	now := time.Now()
	claims := map[string]any{"sub": userID, "sid": sessionID, "iat": now.Unix(), "exp": now.Add(ttl).Unix()}
	if impersonator != "" {
		claims["imp"] = impersonator
	}
	return jwtx.Sign(s.opts.Secret, claims)
}

// newRefresh returns a refresh token "<sessionId>.<secret>" and the hash to store.
func newRefresh(sessionID string) (token, hash string) {
	secret := secure.RandomToken(32)
	return sessionID + "." + secret, secure.SHA256Hex(secret)
}

// splitRefresh parses a refresh token into session ID and secret.
func splitRefresh(token string) (sessionID, secret string, ok bool) {
	i := strings.IndexByte(token, '.')
	if i <= 0 || i == len(token)-1 {
		return "", "", false
	}
	return token[:i], token[i+1:], true
}

// Verify authenticates a bearer token (implements httpx.Verifier): it checks
// the signature/expiry and that the session is still active and the user enabled.
func (s *Service) Verify(ctx context.Context, token string) (authctx.Principal, error) {
	claims, err := jwtx.Verify(s.opts.Secret, token)
	if err != nil {
		return authctx.Principal{}, apperr.Unauthorized("invalid or expired token")
	}
	uid, _ := claims["sub"].(string)
	sid, _ := claims["sid"].(string)
	imp, _ := claims["imp"].(string)
	if uid == "" || sid == "" {
		return authctx.Principal{}, apperr.Unauthorized("invalid token")
	}
	if err := s.checkSession(ctx, uid, sid); err != nil {
		return authctx.Principal{}, err
	}
	return authctx.Principal{UserID: uid, SessionID: sid, ImpersonatorID: imp}, nil
}

// checkSession verifies (with a short cache) that the session is not revoked.
func (s *Service) checkSession(ctx context.Context, uid, sid string) error {
	s.mu.Lock()
	e, ok := s.valid[sid]
	s.mu.Unlock()
	if ok && e.userID == uid && time.Now().Before(e.until) {
		return nil
	}
	sess, err := s.sessions.FindOneOrNil(ctx, bson.M{"_id": sid, "userId": uid})
	if err != nil {
		return err
	}
	if sess == nil || sess.RevokedAt != nil {
		return apperr.Unauthorized("session has been revoked")
	}
	u, err := s.users.Get(ctx, uid)
	if err != nil || u.Status != domain.UserActive {
		return apperr.Unauthorized("account is not active")
	}
	now := time.Now()
	s.mu.Lock()
	s.valid[sid] = validEntry{userID: uid, until: now.Add(validCacheTTL)}
	if len(s.valid) > validCachePruneAt {
		pruneValid(s.valid, now)
	}
	s.mu.Unlock()
	if time.Since(sess.LastSeenAt) > time.Minute {
		if _, err := s.sessions.Raw(ctx, bson.M{"_id": sid}, bson.M{"$set": bson.M{"lastSeenAt": timex.Now()}}, false); err != nil {
			slog.Warn("auth: could not touch session", "session", sid, "err", err)
		}
	}
	return nil
}

// forget drops cached validity for sessions (after revocation).
func (s *Service) forget(sessionIDs ...string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	for _, id := range sessionIDs {
		delete(s.valid, id)
	}
}
