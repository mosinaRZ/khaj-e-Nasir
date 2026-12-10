package logx

import (
	"bytes"
	"errors"
	"log/slog"
	"strings"
	"testing"
)

// TestIfErr logs only real errors.
func TestIfErr(t *testing.T) {
	var buf bytes.Buffer
	old := slog.Default()
	slog.SetDefault(slog.New(slog.NewTextHandler(&buf, nil)))
	defer slog.SetDefault(old)

	IfErr(nil, "should not appear")
	if buf.Len() != 0 {
		t.Fatalf("nil error was logged: %s", buf.String())
	}
	IfErr(errors.New("boom"), "something failed", "id", "42")
	out := buf.String()
	for _, want := range []string{"something failed", "boom", "id=42"} {
		if !strings.Contains(out, want) {
			t.Errorf("log line misses %q: %s", want, out)
		}
	}
}
