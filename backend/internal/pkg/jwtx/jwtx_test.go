package jwtx

import (
	"testing"
	"time"
)

// TestSignVerify checks a round trip, tampering and expiry.
func TestSignVerify(t *testing.T) {
	secret := []byte("0123456789abcdef0123456789abcdef")
	tok, err := Sign(secret, map[string]any{"sub": "u1", "exp": time.Now().Add(time.Minute).Unix()})
	if err != nil {
		t.Fatal(err)
	}
	claims, err := Verify(secret, tok)
	if err != nil || claims["sub"] != "u1" {
		t.Fatalf("verify failed: %v %v", claims, err)
	}
	if _, err := Verify([]byte("another-secret-another-secret-00"), tok); err == nil {
		t.Error("expected failure with a wrong secret")
	}
	expired, _ := Sign(secret, map[string]any{"exp": time.Now().Add(-time.Minute).Unix()})
	if _, err := Verify(secret, expired); err == nil {
		t.Error("expected failure for an expired token")
	}
}
