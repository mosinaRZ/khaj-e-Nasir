package nationalid

import "testing"

// TestValid checks a few known-good and known-bad values.
func TestValid(t *testing.T) {
	if !Valid("0499370899") {
		t.Error("expected 0499370899 to be valid")
	}
	for _, bad := range []string{"", "1234567890", "1111111111", "04993708991", "abcdefghij"} {
		if Valid(bad) {
			t.Errorf("expected %q to be invalid", bad)
		}
	}
}
