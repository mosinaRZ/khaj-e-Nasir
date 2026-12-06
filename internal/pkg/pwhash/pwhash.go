// Package pwhash hashes and verifies passwords with Argon2id.
package pwhash

import (
	"crypto/rand"
	"crypto/subtle"
	"encoding/base64"
	"errors"
	"fmt"
	"strings"

	"golang.org/x/crypto/argon2"
)

// Argon2id parameters (OWASP-recommended baseline for interactive logins).
const (
	timeCost = 1
	memoryKB = 64 * 1024
	threads  = 4
	keyLen   = 32
	saltLen  = 16
	// MinLength is the minimum accepted password length.
	MinLength = 8
)

// Hash returns an encoded Argon2id hash of the password.
func Hash(password string) (string, error) {
	salt := make([]byte, saltLen)
	if _, err := rand.Read(salt); err != nil {
		return "", err
	}
	key := argon2.IDKey([]byte(password), salt, timeCost, memoryKB, threads, keyLen)
	return fmt.Sprintf("argon2id$%d$%d$%d$%s$%s", timeCost, memoryKB, threads,
		base64.RawStdEncoding.EncodeToString(salt), base64.RawStdEncoding.EncodeToString(key)), nil
}

// Verify reports whether password matches the encoded hash.
func Verify(password, encoded string) bool {
	parts := strings.Split(encoded, "$")
	if len(parts) != 6 || parts[0] != "argon2id" {
		return false
	}
	var t, m uint32
	var p uint8
	if _, err := fmt.Sscanf(parts[1]+" "+parts[2]+" "+parts[3], "%d %d %d", &t, &m, &p); err != nil {
		return false
	}
	salt, err1 := base64.RawStdEncoding.DecodeString(parts[4])
	want, err2 := base64.RawStdEncoding.DecodeString(parts[5])
	if err1 != nil || err2 != nil {
		return false
	}
	got := argon2.IDKey([]byte(password), salt, t, m, p, uint32(len(want)))
	return subtle.ConstantTimeCompare(got, want) == 1
}

// burnSalt is the fixed salt used by Burn.
var burnSalt = []byte("khajenasir-burn-")

// Burn performs the same Argon2id work as Verify without comparing anything.
// Login code calls it for unknown accounts so that the response time of "no
// such account" cannot be told apart from a wrong password.
func Burn(password string) {
	_ = argon2.IDKey([]byte(password), burnSalt, timeCost, memoryKB, threads, keyLen)
}

// CheckStrength validates the password policy (minimum length, not blank).
func CheckStrength(password string) error {
	if len(strings.TrimSpace(password)) < MinLength {
		return errors.New("password must be at least 8 characters")
	}
	return nil
}
