// Package nationalid validates Iranian national ID numbers (کد ملی).
package nationalid

// Valid reports whether id is a well-formed 10-digit Iranian national ID
// with a correct check digit.
func Valid(id string) bool {
	if len(id) != 10 {
		return false
	}
	digits := make([]int, 10)
	allSame := true
	for i, r := range id {
		if r < '0' || r > '9' {
			return false
		}
		digits[i] = int(r - '0')
		if digits[i] != digits[0] {
			allSame = false
		}
	}
	if allSame {
		return false
	}
	sum := 0
	for i := 0; i < 9; i++ {
		sum += digits[i] * (10 - i)
	}
	r := sum % 11
	check := r
	if r >= 2 {
		check = 11 - r
	}
	return check == digits[9]
}
