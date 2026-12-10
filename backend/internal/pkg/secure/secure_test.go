package secure

import (
	"strings"
	"testing"
)

// TestRandomDigits returns only digits of the requested length.
func TestRandomDigits(t *testing.T) {
	d := RandomDigits(6)
	if len(d) != 6 || strings.Trim(d, "0123456789") != "" {
		t.Errorf("got %q", d)
	}
}

// TestRandomToken differs between calls.
func TestRandomToken(t *testing.T) {
	if RandomToken(32) == RandomToken(32) {
		t.Error("tokens must be random")
	}
}

// TestSHA256Hex checks a known digest.
func TestSHA256Hex(t *testing.T) {
	const want = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
	if got := SHA256Hex("abc"); got != want {
		t.Errorf("got %s", got)
	}
}
