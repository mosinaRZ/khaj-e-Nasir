package overview

import (
	"testing"
	"time"

	"khajenasir-man/internal/domain"
)

// TestSummarize checks progress counters and the current/next/last picks.
func TestSummarize(t *testing.T) {
	now := time.Date(2026, 12, 1, 12, 30, 0, 0, time.UTC)
	h := func(n int, mode, status string, startHour int) domain.Session {
		st := time.Date(2026, 12, 1, startHour, 0, 0, 0, time.UTC)
		return domain.Session{Number: n, Mode: mode, Status: status, StartsAt: st, EndsAt: st.Add(time.Hour)}
	}
	list := []domain.Session{
		h(1, domain.ModeOnline, domain.SessionHeld, 8),
		h(2, domain.ModeInPerson, domain.SessionHeld, 9),
		h(3, domain.ModeOnline, domain.SessionSuspended, 10),
		h(4, domain.ModeOnline, domain.SessionPlanned, 12),
		h(5, domain.ModeOnline, domain.SessionPlanned, 14),
	}
	p, cur, next, last := summarize(list, now, nil)
	if p.Total != 5 || p.Held != 2 || p.HeldOnline != 1 || p.HeldInPerson != 1 || p.Suspended != 1 || p.Remaining != 1 {
		t.Errorf("progress: %+v", p)
	}
	if cur == nil || cur.Number != 4 || next == nil || next.Number != 5 || last == nil || last.Number != 2 {
		t.Errorf("current/next/last: %+v %+v %+v", cur, next, last)
	}
}
