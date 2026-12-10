// Package phone normalises Iranian mobile numbers to a canonical form.
package phone

import (
	"errors"
	"regexp"
	"strings"

	"khajenasir-man/internal/pkg/persian"
)

// mobileRe matches the canonical 11-digit Iranian mobile format.
var mobileRe = regexp.MustCompile(`^09\d{9}$`)

// Normalize converts inputs such as "+98 912 123 4567", "0098912...",
// "912..." or Persian-digit numbers into the canonical "09XXXXXXXXX" form.
func Normalize(raw string) (string, error) {
	s := persian.ToASCIIDigits(strings.TrimSpace(raw))
	s = strings.NewReplacer(" ", "", "-", "", "(", "", ")", "", "+", "").Replace(s)
	switch {
	case strings.HasPrefix(s, "0098"):
		s = "0" + s[4:]
	case strings.HasPrefix(s, "98") && len(s) == 12:
		s = "0" + s[2:]
	case strings.HasPrefix(s, "9") && len(s) == 10:
		s = "0" + s
	}
	if !mobileRe.MatchString(s) {
		return "", errors.New("invalid Iranian mobile number")
	}
	return s, nil
}
