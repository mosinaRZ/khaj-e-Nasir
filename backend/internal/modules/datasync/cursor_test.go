package datasync

import (
	"testing"
	"time"
)

// TestCursorRoundTrip checks cursor encoding and parsing.
func TestCursorRoundTrip(t *testing.T) {
	c := Cursor{At: time.UnixMilli(1_700_000_000_123).UTC(), ID: "abc"}
	got, err := ParseCursor(c.Encode())
	if err != nil || !got.At.Equal(c.At) || got.ID != "abc" {
		t.Fatalf("round trip failed: %+v %v", got, err)
	}
	if z, err := ParseCursor(""); err != nil || !z.At.IsZero() {
		t.Fatal("empty cursor must be the zero cursor")
	}
	if _, err := ParseCursor("garbage"); err == nil {
		t.Fatal("expected an error for an invalid cursor")
	}
}
