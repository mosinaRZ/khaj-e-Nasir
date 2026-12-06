package auth

import (
	"testing"
	"time"

	"khajenasir-man/internal/domain"
)

// TestSplitRefresh checks the "<sessionId>.<secret>" token format.
func TestSplitRefresh(t *testing.T) {
	sid, secret, ok := splitRefresh("abc.def.ghi")
	if !ok || sid != "abc" || secret != "def.ghi" {
		t.Fatalf("got %q %q %v", sid, secret, ok)
	}
	for _, bad := range []string{"", "nodot", ".secret", "session."} {
		if _, _, ok := splitRefresh(bad); ok {
			t.Errorf("%q must be rejected", bad)
		}
	}
}

// TestNewRefreshRoundTrip checks that a new token matches the hash stored for it.
func TestNewRefreshRoundTrip(t *testing.T) {
	tok, hash := newRefresh("sess1")
	sid, secret, ok := splitRefresh(tok)
	if !ok || sid != "sess1" || hashSecret(secret) != hash {
		t.Fatalf("round trip failed: %q %q %v", sid, secret, ok)
	}
	if tok2, _ := newRefresh("sess1"); tok2 == tok {
		t.Error("tokens must be random")
	}
}

// TestRefreshExpired verifies that REFRESH_TTL is enforced, including for
// sessions created before the expiry was stored.
func TestRefreshExpired(t *testing.T) {
	now := time.Now()
	ttl := 24 * time.Hour
	mk := func(exp, seen time.Time) *domain.AuthSession {
		s := &domain.AuthSession{RefreshExpiresAt: exp, LastSeenAt: seen}
		s.CreatedAt = seen
		return s
	}
	cases := []struct {
		name string
		sess *domain.AuthSession
		want bool
	}{
		{"stored expiry in the future", mk(now.Add(time.Hour), now.Add(-100*time.Hour)), false},
		{"stored expiry in the past", mk(now.Add(-time.Second), now), true},
		{"legacy session seen recently", mk(time.Time{}, now.Add(-time.Hour)), false},
		{"legacy session idle longer than the TTL", mk(time.Time{}, now.Add(-48*time.Hour)), true},
	}
	for _, c := range cases {
		if got := refreshExpired(c.sess, ttl, now); got != c.want {
			t.Errorf("%s: got %v, want %v", c.name, got, c.want)
		}
	}
	if !refreshExpired(mk(time.Time{}, now.Add(-31*24*time.Hour)), 0, now) {
		t.Error("a non-positive TTL must fall back to the default, not disable expiry")
	}
}

// TestRefreshExpiry checks the configured and the fallback lifetime.
func TestRefreshExpiry(t *testing.T) {
	now := time.Now()
	s := &Service{opts: Options{RefreshTTL: time.Hour}}
	if got := s.refreshExpiry(now); !got.Equal(now.Add(time.Hour)) {
		t.Errorf("got %v", got)
	}
	s = &Service{}
	if got := s.refreshExpiry(now); !got.Equal(now.Add(defaultRefreshTTL)) {
		t.Errorf("fallback: got %v", got)
	}
}

// TestPruneValid removes only expired cache entries.
func TestPruneValid(t *testing.T) {
	now := time.Now()
	m := map[string]validEntry{
		"old":  {userID: "u", until: now.Add(-time.Second)},
		"live": {userID: "u", until: now.Add(time.Minute)},
	}
	pruneValid(m, now)
	if _, ok := m["old"]; ok {
		t.Error("expired entry was kept")
	}
	if _, ok := m["live"]; !ok {
		t.Error("live entry was removed")
	}
}

// TestOTPHashBinding makes sure a code is bound to phone and purpose.
func TestOTPHashBinding(t *testing.T) {
	base := otpHash("09120000000", "login", "123456")
	if base != otpHash("09120000000", "login", "123456") {
		t.Error("hash must be deterministic")
	}
	for _, other := range []string{
		otpHash("09120000001", "login", "123456"),
		otpHash("09120000000", "reset", "123456"),
		otpHash("09120000000", "login", "654321"),
	} {
		if other == base {
			t.Error("hash must depend on phone, purpose and code")
		}
	}
}

// TestPurposeAllowed ties OTP purposes to account states.
func TestPurposeAllowed(t *testing.T) {
	if !purposeAllowed(domain.OTPActivate, domain.UserPending) || purposeAllowed(domain.OTPActivate, domain.UserActive) {
		t.Error("activation is only for pending accounts")
	}
	if !purposeAllowed(domain.OTPLogin, domain.UserActive) || purposeAllowed(domain.OTPLogin, domain.UserPending) || purposeAllowed(domain.OTPLogin, domain.UserInactive) {
		t.Error("login codes are only for active accounts")
	}
}

// TestIPPrefix groups IPv4 addresses by /24 and leaves other values alone.
func TestIPPrefix(t *testing.T) {
	if got := ipPrefix("10.1.2.3"); got != "10.1.2" {
		t.Errorf("got %q", got)
	}
	if got := ipPrefix("::1"); got != "::1" {
		t.Errorf("got %q", got)
	}
}

// TestClip truncates long values.
func TestClip(t *testing.T) {
	if clip("abcdef", 3) != "abc" || clip("ab", 3) != "ab" {
		t.Error("clip misbehaves")
	}
}

// TestImpersonateRefusesWithoutHierarchy makes the feature fail closed.
func TestImpersonateRefusesWithoutHierarchy(t *testing.T) {
	s := &Service{}
	if _, err := s.Impersonate(testCtx(), "a", "b"); err == nil {
		t.Fatal("impersonation must be refused when no hierarchy is configured")
	}
	if _, err := s.Impersonate(testCtx(), "a", "a"); err == nil {
		t.Fatal("impersonating oneself must be refused")
	}
}
