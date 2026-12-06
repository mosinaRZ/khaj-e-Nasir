package attendance

import (
	"testing"
	"time"

	"khajenasir-man/internal/domain"
)

// TestEditTime prefers a plausible client clock and ignores one in the future.
func TestEditTime(t *testing.T) {
	now := time.Date(2026, 1, 10, 12, 0, 0, 0, time.UTC)
	if got := editTime(time.Time{}, now); !got.Equal(now) {
		t.Errorf("no client time: got %v", got)
	}
	past := now.Add(-3 * time.Hour)
	if got := editTime(past, now); !got.Equal(past) {
		t.Errorf("offline edit keeps its own time: got %v", got)
	}
	if got := editTime(now.Add(time.Hour), now); !got.Equal(now) {
		t.Errorf("a clock running ahead must be ignored: got %v", got)
	}
	if got := editTime(now.Add(time.Minute), now); !got.Equal(now.Add(time.Minute)) {
		t.Errorf("small skew is tolerated: got %v", got)
	}
}

// TestIsStale makes sure an old offline queue cannot overwrite a newer edit.
func TestIsStale(t *testing.T) {
	base := time.Date(2026, 1, 10, 12, 0, 0, 0, time.UTC)
	withClient := &domain.Attendance{ClientTime: base}
	withServer := &domain.Attendance{RecordedAt: base}
	cases := []struct {
		name     string
		cur      *domain.Attendance
		incoming time.Time
		want     bool
	}{
		{"older than the stored client time", withClient, base.Add(-time.Minute), true},
		{"newer than the stored client time", withClient, base.Add(time.Minute), false},
		{"same instant is accepted", withClient, base, false},
		{"older than a server-side record", withServer, base.Add(-time.Hour), true},
		{"newer than a server-side record", withServer, base.Add(time.Second), false},
	}
	for _, c := range cases {
		if got := isStale(c.cur, c.incoming); got != c.want {
			t.Errorf("%s: got %v, want %v", c.name, got, c.want)
		}
	}
}
