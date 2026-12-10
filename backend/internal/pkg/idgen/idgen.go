// Package idgen generates sortable, collision-resistant identifiers.
package idgen

import (
	"crypto/rand"
	"encoding/hex"
	"fmt"
	"time"
)

// New returns a 32-character hex identifier: 12 hex chars of the current
// unix time in milliseconds (so IDs sort by creation time) followed by
// 20 hex chars of cryptographic randomness.
func New() string {
	var b [10]byte
	if _, err := rand.Read(b[:]); err != nil {
		panic("idgen: entropy source failed: " + err.Error())
	}
	return fmt.Sprintf("%012x%s", time.Now().UnixMilli(), hex.EncodeToString(b[:]))
}
