package attendance

import "testing"

// TestStatusFor verifies the grace-period rule (15 minutes of tolerance).
func TestStatusFor(t *testing.T) {
	cases := []struct {
		absent bool
		delay  int
		want   string
	}{
		{false, 0, "present"},
		{false, 15, "present"},
		{false, 16, "late"},
		{false, 40, "late"},
		{true, 0, "absent"},
		{true, 30, "absent"},
	}
	for _, c := range cases {
		if got := StatusFor(c.absent, c.delay, 15); got != c.want {
			t.Errorf("StatusFor(%v,%d) = %s, want %s", c.absent, c.delay, got, c.want)
		}
	}
}
