package payroll

import (
	"testing"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
)

// TestDecidable locks rejected and edited lines (and adjustment lines).
func TestDecidable(t *testing.T) {
	cases := []struct {
		name    string
		line    domain.PayrollLine
		wantErr bool
	}{
		{"pending", domain.PayrollLine{Decision: domain.DecPending}, false},
		{"approved can be re-decided", domain.PayrollLine{Decision: domain.DecApproved}, false},
		{"rejected is final", domain.PayrollLine{Decision: domain.DecRejected}, true},
		{"edited is final", domain.PayrollLine{Decision: domain.DecEdited}, true},
		{"rejected but flagged for review", domain.PayrollLine{Decision: domain.DecRejected, NeedsReview: true}, false},
		{"adjustment line", domain.PayrollLine{Decision: domain.DecApproved, AdjustsLineID: "l1"}, true},
	}
	for _, c := range cases {
		err := decidable(c.line)
		if (err != nil) != c.wantErr {
			t.Errorf("%s: err=%v wantErr=%v", c.name, err, c.wantErr)
		}
		if err != nil && !apperr.Is(err, "line_locked") {
			t.Errorf("%s: expected the line_locked code, got %v", c.name, err)
		}
	}
}

// TestCheckEditAmount bounds the new amount and keeps its sign consistent.
func TestCheckEditAmount(t *testing.T) {
	pay := domain.PayrollLine{Kind: domain.LineSession, Amount: 1_000_000}
	ded := domain.PayrollLine{Kind: domain.LineDeduction, Amount: -500_000}
	cases := []struct {
		name    string
		line    domain.PayrollLine
		amount  int64
		wantErr bool
	}{
		{"payment raised", pay, 2_000_000, false},
		{"payment set to zero", pay, 0, false},
		{"payment turned negative", pay, -1, true},
		{"payment above the cap", pay, maxLineAmount + 1, true},
		{"deduction reduced", ded, -100_000, false},
		{"deduction turned into a payment", ded, 1, true},
		{"deduction below the cap", ded, -maxLineAmount - 1, true},
	}
	for _, c := range cases {
		if err := checkEditAmount(c.line, c.amount); (err != nil) != c.wantErr {
			t.Errorf("%s: err=%v wantErr=%v", c.name, err, c.wantErr)
		}
	}
}
