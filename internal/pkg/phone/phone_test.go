package phone

import "testing"

// TestNormalize covers the accepted input shapes.
func TestNormalize(t *testing.T) {
	for _, in := range []string{"09121234567", "+98 912 123 4567", "00989121234567", "9121234567", "۰۹۱۲۱۲۳۴۵۶۷"} {
		got, err := Normalize(in)
		if err != nil || got != "09121234567" {
			t.Errorf("Normalize(%q) = %q, %v", in, got, err)
		}
	}
	if _, err := Normalize("12345"); err == nil {
		t.Error("expected an error for an invalid number")
	}
}
