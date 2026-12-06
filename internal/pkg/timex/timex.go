// Package timex centralises time handling: UTC storage, Tehran-local
// interpretation of schedule clocks, and an overridable "now" for tests.
package timex

import (
	"fmt"
	"time"
)

// Tehran is the Asia/Tehran location (falls back to a fixed UTC+3:30 zone
// when the tz database is unavailable; Iran has had no DST since 2022).
var Tehran = loadTehran()

// nowFunc is the clock used by Now; tests may replace it via SetNow.
var nowFunc = func() time.Time { return time.Now().UTC() }

// loadTehran loads the Tehran time zone or returns a fixed-offset fallback.
func loadTehran() *time.Location {
	loc, err := time.LoadLocation("Asia/Tehran")
	if err != nil {
		return time.FixedZone("IRST", 3*3600+1800)
	}
	return loc
}

// Now returns the current time in UTC.
func Now() time.Time { return nowFunc() }

// SetNow replaces the clock used by Now (intended for tests only).
func SetNow(f func() time.Time) { nowFunc = f }

// ParseDate parses a "YYYY-MM-DD" string into a UTC midnight time.
func ParseDate(s string) (time.Time, error) { return time.Parse("2006-01-02", s) }

// DateString formats the UTC calendar date of t as "YYYY-MM-DD".
func DateString(t time.Time) string { return t.UTC().Format("2006-01-02") }

// ParseClock parses an "HH:MM" clock string into hour and minute.
func ParseClock(s string) (int, int, error) {
	var h, m int
	if _, err := fmt.Sscanf(s, "%d:%d", &h, &m); err != nil {
		return 0, 0, fmt.Errorf("invalid clock %q, expected HH:MM", s)
	}
	if h < 0 || h > 23 || m < 0 || m > 59 {
		return 0, 0, fmt.Errorf("clock %q out of range", s)
	}
	return h, m, nil
}

// CombineTehran returns the UTC instant for the given calendar date (taken
// from the UTC date fields of date) at the given Tehran-local HH:MM clock.
func CombineTehran(date time.Time, clock string) (time.Time, error) {
	h, m, err := ParseClock(clock)
	if err != nil {
		return time.Time{}, err
	}
	y, mo, d := date.Date()
	return time.Date(y, mo, d, h, m, 0, 0, Tehran).UTC(), nil
}

// TehranDate returns UTC midnight of the Tehran-local calendar date of t.
func TehranDate(t time.Time) time.Time {
	l := t.In(Tehran)
	return time.Date(l.Year(), l.Month(), l.Day(), 0, 0, 0, 0, time.UTC)
}
