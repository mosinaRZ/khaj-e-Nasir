package appmeta

import "testing"

// TestCompareVersions checks numeric (not lexical) version ordering.
func TestCompareVersions(t *testing.T) {
	cases := []struct {
		a, b string
		want int
	}{
		{"1.2.10", "1.2.9", 1}, {"1.2", "1.2.0", 0}, {"2.0.0", "10.0.0", -1}, {"1.0.0", "1.0.0", 0}, {"0.9", "1.0", -1},
	}
	for _, c := range cases {
		if got := CompareVersions(c.a, c.b); got != c.want {
			t.Errorf("CompareVersions(%q,%q) = %d, want %d", c.a, c.b, got, c.want)
		}
	}
}
