package auth

import (
	"khajenasir-man/internal/pkg/idgen"
	"khajenasir-man/internal/pkg/secure"
)

// newSessionID returns a fresh session identifier.
func newSessionID() string { return idgen.New() }

// hashSecret hashes a refresh-token secret for at-rest comparison.
func hashSecret(secret string) string { return secure.SHA256Hex(secret) }
