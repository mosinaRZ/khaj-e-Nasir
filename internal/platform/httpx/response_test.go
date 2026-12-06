package httpx

import (
	"net/http/httptest"
	"strings"
	"testing"

	"khajenasir-man/internal/platform/apperr"
)

type decodeTarget struct {
	Name string `json:"name"`
	Age  int    `json:"age"`
}

// decodeBody runs Decode on a request with the given body.
func decodeBody(body string) error {
	r := httptest.NewRequest("POST", "/", strings.NewReader(body))
	var in decodeTarget
	return Decode(r, &in)
}

// TestDecode checks strict decoding and that decoder internals never leak.
func TestDecode(t *testing.T) {
	if err := decodeBody(`{"name":"Ali","age":3}`); err != nil {
		t.Fatalf("valid body rejected: %v", err)
	}
	bad := map[string]string{
		"unknown field": `{"name":"Ali","admin":true}`,
		"wrong type":    `{"name":"Ali","age":"three"}`,
		"syntax":        `{"name":`,
		"empty":         ``,
		"two values":    `{"name":"a"}{"name":"b"}`,
	}
	for what, body := range bad {
		err := decodeBody(body)
		ae, ok := apperr.As(err)
		if !ok || ae.Status != 400 {
			t.Errorf("%s: want a 400 apperr, got %v", what, err)
			continue
		}
		if strings.Contains(ae.Message, "json:") || strings.Contains(ae.Message, "Go struct") {
			t.Errorf("%s: decoder internals leaked: %q", what, ae.Message)
		}
	}
}

// TestPageParamsBounds verifies the skip cap (a huge page must not translate
// into a multi-million-document skip).
func TestPageParamsBounds(t *testing.T) {
	for _, limit := range []string{"1", "50", "200", "9999"} {
		r := httptest.NewRequest("GET", "/?page=100000000&limit="+limit, nil)
		page, lim := PageParams(r)
		if lim < 1 || lim > 200 {
			t.Errorf("limit %s gave %d", limit, lim)
		}
		if (page-1)*lim > maxSkip {
			t.Errorf("limit %s page %d skips %d rows (> %d)", limit, page, (page-1)*lim, maxSkip)
		}
	}
	r := httptest.NewRequest("GET", "/", nil)
	if page, lim := PageParams(r); page != 1 || lim != 50 {
		t.Errorf("defaults: got page %d limit %d", page, lim)
	}
}

// TestQueryInt checks clamping and defaults.
func TestQueryInt(t *testing.T) {
	r := httptest.NewRequest("GET", "/?n=500&m=-4&x=abc", nil)
	if v := QueryInt(r, "n", 1, 1, 100); v != 100 {
		t.Errorf("max clamp: %d", v)
	}
	if v := QueryInt(r, "m", 1, 1, 100); v != 1 {
		t.Errorf("min clamp: %d", v)
	}
	if v := QueryInt(r, "x", 7, 1, 100); v != 7 {
		t.Errorf("default: %d", v)
	}
}

// TestRequireChanges rejects empty patches.
func TestRequireChanges(t *testing.T) {
	if err := RequireChanges(map[string]any{}); err == nil {
		t.Error("an empty patch must be rejected")
	}
	if err := RequireChanges(map[string]any{"a": 1}); err != nil {
		t.Error(err)
	}
	var s *string
	m := map[string]any{}
	Put(m, "k", s)
	if len(m) != 0 {
		t.Error("a nil pointer must not be put into the patch")
	}
	v := "x"
	Put(m, "k", &v)
	if m["k"] != "x" {
		t.Error("a non-nil pointer must be put into the patch")
	}
}
