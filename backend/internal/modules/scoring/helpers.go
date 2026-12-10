package scoring

import "khajenasir-man/internal/platform/apperr"

// isDuplicate reports whether err is a unique-constraint violation.
func isDuplicate(err error) bool { return apperr.Is(err, "duplicate") }
