package pwhash

import "testing"

// TestHashVerify round-trips a password and rejects a wrong one.
func TestHashVerify(t *testing.T) {
	h, err := Hash("correct horse battery")
	if err != nil {
		t.Fatal(err)
	}
	if !Verify("correct horse battery", h) {
		t.Error("the right password must verify")
	}
	if Verify("wrong password", h) {
		t.Error("a wrong password must not verify")
	}
	if Verify("anything", "not-a-hash") {
		t.Error("a malformed hash must not verify")
	}
}

// TestCheckStrength enforces the minimum length.
func TestCheckStrength(t *testing.T) {
	if CheckStrength("short") == nil || CheckStrength("        ") == nil {
		t.Error("short or blank passwords must be rejected")
	}
	if err := CheckStrength("long-enough-password"); err != nil {
		t.Error(err)
	}
}

// TestBurn must not panic for any input.
func TestBurn(t *testing.T) {
	Burn("")
	Burn("some password")
}
