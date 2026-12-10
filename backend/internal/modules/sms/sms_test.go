package sms

import (
	"context"
	"strings"
	"testing"

	"khajenasir-man/internal/domain"
)

// TestRender replaces placeholders and trims the result.
func TestRender(t *testing.T) {
	got := render("  Hello {name}, code {code}  ", map[string]string{"name": "Ali", "code": "1234"})
	if got != "Hello Ali, code 1234" {
		t.Errorf("got %q", got)
	}
	if render("no params {x}", nil) != "no params {x}" {
		t.Error("unknown placeholders must stay untouched")
	}
}

// TestBuild covers category defaults, the promo footer and empty bodies.
func TestBuild(t *testing.T) {
	s := &Service{}
	ctx := context.Background()
	row, err := s.build(ctx, Request{To: "09120000000", Body: "hi"}, domain.SMSQueued)
	if err != nil {
		t.Fatal(err)
	}
	if row.Category != domain.SMSService || row.Body != "hi" || row.Status != domain.SMSQueued {
		t.Errorf("unexpected row %+v", row)
	}
	promo, err := s.build(ctx, Request{To: "09120000000", Body: "sale", Category: domain.SMSPromo}, domain.SMSHeld)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.HasSuffix(promo.Body, promoFooter) || promo.Status != domain.SMSHeld {
		t.Errorf("promo message needs the opt-out footer: %q", promo.Body)
	}
	if _, err := s.build(ctx, Request{To: "09120000000"}, domain.SMSQueued); err == nil {
		t.Error("an empty body must be rejected")
	}
}

// TestRetryPolicy keeps the backoff table consistent with the attempt limit,
// which the stuck-message recovery relies on.
func TestRetryPolicy(t *testing.T) {
	if len(backoff) < maxAttempts-1 {
		t.Fatalf("backoff has %d entries for %d attempts", len(backoff), maxAttempts)
	}
	if stuckAfter <= 0 || recoverEvery <= 0 || insertChunk <= 0 {
		t.Error("timing and chunk constants must be positive")
	}
}
