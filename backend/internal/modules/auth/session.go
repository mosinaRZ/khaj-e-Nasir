package auth

import (
	"context"
	"log/slog"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/mongox"
)

// DeviceInfo describes the client device a session belongs to.
type DeviceInfo struct {
	Name       string `json:"name"`
	Platform   string `json:"platform"`
	AppVersion string `json:"appVersion"`
}

// DeviceView is the API representation of a logged-in device.
type DeviceView struct {
	ID         string    `json:"id"`
	Name       string    `json:"name"`
	Platform   string    `json:"platform"`
	AppVersion string    `json:"appVersion,omitempty"`
	IP         string    `json:"ip,omitempty"`
	LastSeenAt time.Time `json:"lastSeenAt"`
	CreatedAt  time.Time `json:"createdAt"`
	Current    bool      `json:"current"`
}

// platformImpersonation marks sessions created by impersonation.
const platformImpersonation = "impersonation"

// createSession stores a new device session and returns its token pair.
func (s *Service) createSession(ctx context.Context, u *domain.User, dev DeviceInfo) (*TokenPair, error) {
	meta := authctx.MetaFrom(ctx)
	now := timex.Now()
	sess := &domain.AuthSession{UserID: u.ID, DeviceName: clip(dev.Name, 80), Platform: clip(strings.ToLower(dev.Platform), 20),
		AppVersion: clip(dev.AppVersion, 20), IP: meta.IP, UserAgent: clip(meta.UserAgent, 200), LastSeenAt: now,
		RefreshExpiresAt: s.refreshExpiry(now)}
	sess.ID = newSessionID()
	refresh, hash := newRefresh(sess.ID)
	sess.RefreshHash = hash
	if err := s.sessions.Insert(ctx, sess); err != nil {
		return nil, err
	}
	access, err := s.signAccess(u.ID, sess.ID, "", s.opts.AccessTTL)
	if err != nil {
		return nil, err
	}
	return &TokenPair{AccessToken: access, RefreshToken: refresh, ExpiresIn: int(s.opts.AccessTTL.Seconds()),
		SessionID: sess.ID, UserID: u.ID, UserKind: string(u.Kind)}, nil
}

// clip truncates a string to at most n bytes.
func clip(v string, n int) string {
	if len(v) > n {
		return v[:n]
	}
	return v
}

// refreshExpiry returns the moment a refresh token issued at now stops being valid.
func (s *Service) refreshExpiry(now time.Time) time.Time {
	ttl := s.opts.RefreshTTL
	if ttl <= 0 {
		ttl = defaultRefreshTTL
	}
	return now.Add(ttl)
}

// refreshExpired reports whether a session's refresh token is past its
// lifetime. Sessions created before the expiry was recorded fall back to their
// last activity (or creation time) plus the TTL.
func refreshExpired(sess *domain.AuthSession, ttl time.Duration, now time.Time) bool {
	if ttl <= 0 {
		ttl = defaultRefreshTTL
	}
	exp := sess.RefreshExpiresAt
	if exp.IsZero() {
		base := sess.LastSeenAt
		if base.IsZero() {
			base = sess.CreatedAt
		}
		exp = base.Add(ttl)
	}
	return !now.Before(exp)
}

// Refresh rotates the refresh token and issues a new access token. A reused
// (already rotated) refresh token revokes the whole session, and a token past
// the configured refresh TTL is rejected and ends its session.
func (s *Service) Refresh(ctx context.Context, token string) (*TokenPair, error) {
	bad := apperr.Unauthorized("invalid refresh token")
	sid, secret, ok := splitRefresh(token)
	if !ok {
		return nil, bad
	}
	sess, err := s.sessions.FindOneOrNil(ctx, bson.M{"_id": sid})
	if err != nil {
		return nil, err
	}
	if sess == nil || sess.RevokedAt != nil {
		return nil, bad
	}
	hash := hashSecret(secret)
	switch {
	case hash == sess.PrevRefreshHash && sess.PrevRefreshHash != "":
		s.revokeQuietly(ctx, sess.UserID, sid, "refresh_reuse")
		return nil, bad
	case hash != sess.RefreshHash:
		return nil, bad
	}
	now := timex.Now()
	if refreshExpired(sess, s.opts.RefreshTTL, now) {
		s.revokeQuietly(ctx, sess.UserID, sid, "refresh_expired")
		return nil, bad
	}
	u, err := s.users.Get(ctx, sess.UserID)
	if err != nil || u.Status != domain.UserActive {
		return nil, bad
	}
	// The rotation is conditional on the hash that was just verified: if two
	// requests present the same token at once only one of them wins.
	newTok, newHash := newRefresh(sid)
	n, err := s.sessions.Raw(ctx, bson.M{"_id": sid, "refreshHash": sess.RefreshHash, "revokedAt": nil},
		bson.M{"$set": bson.M{"refreshHash": newHash, "prevRefreshHash": sess.RefreshHash,
			"refreshExpiresAt": s.refreshExpiry(now), "lastSeenAt": now}}, false)
	if err != nil {
		return nil, err
	}
	if n == 0 {
		return nil, bad
	}
	access, err := s.signAccess(u.ID, sid, "", s.opts.AccessTTL)
	if err != nil {
		return nil, err
	}
	return &TokenPair{AccessToken: access, RefreshToken: newTok, ExpiresIn: int(s.opts.AccessTTL.Seconds()),
		SessionID: sid, UserID: u.ID, UserKind: string(u.Kind)}, nil
}

// activeSessions returns a user's non-revoked device sessions (no impersonation).
func (s *Service) activeSessions(ctx context.Context, userID string) ([]domain.AuthSession, error) {
	list, err := s.sessions.Find(ctx, bson.M{"userId": userID, "revokedAt": nil}, mongox.FindOpts{Sort: bson.D{{Key: "lastSeenAt", Value: -1}}})
	if err != nil {
		return nil, err
	}
	out := list[:0]
	for _, x := range list {
		if x.Platform != platformImpersonation {
			out = append(out, x)
		}
	}
	return out, nil
}

// ListDevices returns the user's devices; currentID marks the caller's own.
func (s *Service) ListDevices(ctx context.Context, userID, currentID string) ([]DeviceView, error) {
	list, err := s.activeSessions(ctx, userID)
	if err != nil {
		return nil, err
	}
	return toDeviceViews(list, currentID), nil
}

// toDeviceViews converts sessions to API views.
func toDeviceViews(list []domain.AuthSession, currentID string) []DeviceView {
	out := make([]DeviceView, 0, len(list))
	for _, x := range list {
		out = append(out, DeviceView{ID: x.ID, Name: x.DeviceName, Platform: x.Platform, AppVersion: x.AppVersion,
			IP: x.IP, LastSeenAt: x.LastSeenAt, CreatedAt: x.CreatedAt, Current: x.ID == currentID})
	}
	return out
}

// RevokeDevice force-logs-out one session of a user.
func (s *Service) RevokeDevice(ctx context.Context, userID, sessionID, reason string) error {
	return s.revokeSession(ctx, userID, sessionID, reason)
}

// revokeSession marks one session as revoked.
func (s *Service) revokeSession(ctx context.Context, userID, sessionID, reason string) error {
	n, err := s.sessions.Raw(ctx, bson.M{"_id": sessionID, "userId": userID, "revokedAt": nil},
		bson.M{"$set": bson.M{"revokedAt": timex.Now(), "revokedReason": reason}}, false)
	s.forget(sessionID)
	if err != nil {
		return err
	}
	if n == 0 {
		return apperr.NotFound("device")
	}
	return nil
}

// revokeQuietly revokes a session on a path that already fails the request; a
// failure to revoke is logged because the caller cannot act on it.
func (s *Service) revokeQuietly(ctx context.Context, userID, sessionID, reason string) {
	if err := s.revokeSession(ctx, userID, sessionID, reason); err != nil && !apperr.Is(err, "not_found") {
		slog.Warn("auth: could not revoke session", "session", sessionID, "reason", reason, "err", err)
	}
}

// RevokeAll revokes every session of a user except exceptID (may be empty).
func (s *Service) RevokeAll(ctx context.Context, userID, reason, exceptID string) error {
	list, err := s.sessions.Find(ctx, bson.M{"userId": userID, "revokedAt": nil}, mongox.FindOpts{})
	if err != nil {
		return err
	}
	for _, x := range list {
		if x.ID == exceptID {
			continue
		}
		if err := s.revokeSession(ctx, userID, x.ID, reason); err != nil && !apperr.Is(err, "not_found") {
			return err
		}
	}
	return nil
}

// Logout revokes the caller's current session.
func (s *Service) Logout(ctx context.Context, userID, sessionID string) error {
	return s.revokeSession(ctx, userID, sessionID, "logout")
}
