package jalali

import (
	"testing"
	"time"
)

// TestRoundTrip checks known Jalali/Gregorian pairs in both directions.
func TestRoundTrip(t *testing.T) {
	cases := []struct {
		j Date
		g time.Time
	}{
		{Date{1405, 1, 1}, time.Date(2026, 3, 21, 0, 0, 0, 0, time.UTC)},
		{Date{1406, 1, 1}, time.Date(2027, 3, 21, 0, 0, 0, 0, time.UTC)},
		{Date{1405, 9, 10}, time.Date(2026, 12, 1, 0, 0, 0, 0, time.UTC)},
	}
	for _, c := range cases {
		if got := ToTime(c.j); !got.Equal(c.g) {
			t.Errorf("ToTime(%v) = %v, want %v", c.j, got, c.g)
		}
		if got := FromGregorian(c.g.Year(), int(c.g.Month()), c.g.Day()); got != c.j {
			t.Errorf("FromGregorian(%v) = %v, want %v", c.g, got, c.j)
		}
	}
}

// TestMonthRange verifies that month ranges are contiguous.
func TestMonthRange(t *testing.T) {
	s1, e1 := MonthRange(1405, 9)
	s2, _ := MonthRange(1405, 10)
	if !e1.Equal(s2) || !s1.Before(e1) {
		t.Fatalf("month ranges are not contiguous: %v %v %v", s1, e1, s2)
	}
}
