// Package persian provides helpers for rendering numbers in Persian.
package persian

import (
	"strconv"
	"strings"
)

// Digits replaces ASCII digits in s with Persian digits.
func Digits(s string) string {
	var b strings.Builder
	for _, r := range s {
		if r >= '0' && r <= '9' {
			b.WriteRune('۰' + (r - '0'))
		} else {
			b.WriteRune(r)
		}
	}
	return b.String()
}

// Money formats an integer amount (rials) with Persian digits and the
// Arabic thousands separator, e.g. 1234567 -> "۱٬۲۳۴٬۵۶۷".
func Money(amount int64) string {
	neg := amount < 0
	if neg {
		amount = -amount
	}
	s := strconv.FormatInt(amount, 10)
	var parts []string
	for len(s) > 3 {
		parts = append([]string{s[len(s)-3:]}, parts...)
		s = s[:len(s)-3]
	}
	parts = append([]string{s}, parts...)
	out := Digits(strings.Join(parts, "٬"))
	if neg {
		out = "-" + out
	}
	return out
}

// ToASCIIDigits converts Persian and Arabic-Indic digits in s to ASCII.
func ToASCIIDigits(s string) string {
	var b strings.Builder
	for _, r := range s {
		switch {
		case r >= '۰' && r <= '۹':
			b.WriteRune('0' + (r - '۰'))
		case r >= '٠' && r <= '٩':
			b.WriteRune('0' + (r - '٠'))
		default:
			b.WriteRune(r)
		}
	}
	return b.String()
}
