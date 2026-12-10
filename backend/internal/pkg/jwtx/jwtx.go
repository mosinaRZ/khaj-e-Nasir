// Package jwtx implements minimal HS256 JSON Web Tokens using only the
// standard library. It is used for access tokens and LiveKit tokens.
package jwtx

import (
	"crypto/hmac"
	"crypto/sha256"
	"encoding/base64"
	"encoding/json"
	"errors"
	"strings"
	"time"
)

// header is the fixed JOSE header for HS256 tokens.
const header = `{"alg":"HS256","typ":"JWT"}`

// ErrInvalid is returned for any malformed, forged or expired token.
var ErrInvalid = errors.New("invalid token")

// Sign returns a compact HS256 token carrying the given claims.
func Sign(secret []byte, claims map[string]any) (string, error) {
	payload, err := json.Marshal(claims)
	if err != nil {
		return "", err
	}
	enc := base64.RawURLEncoding
	signingInput := enc.EncodeToString([]byte(header)) + "." + enc.EncodeToString(payload)
	return signingInput + "." + enc.EncodeToString(mac(secret, signingInput)), nil
}

// Verify checks the signature and the exp/nbf claims, and returns all claims.
func Verify(secret []byte, token string) (map[string]any, error) {
	parts := strings.Split(token, ".")
	if len(parts) != 3 {
		return nil, ErrInvalid
	}
	enc := base64.RawURLEncoding
	sig, err := enc.DecodeString(parts[2])
	if err != nil || !hmac.Equal(sig, mac(secret, parts[0]+"."+parts[1])) {
		return nil, ErrInvalid
	}
	hdr, err := enc.DecodeString(parts[0])
	if err != nil {
		return nil, ErrInvalid
	}
	var h map[string]any
	if json.Unmarshal(hdr, &h) != nil || h["alg"] != "HS256" {
		return nil, ErrInvalid
	}
	raw, err := enc.DecodeString(parts[1])
	if err != nil {
		return nil, ErrInvalid
	}
	var claims map[string]any
	if json.Unmarshal(raw, &claims) != nil {
		return nil, ErrInvalid
	}
	now := float64(time.Now().Unix())
	if exp, ok := claims["exp"].(float64); ok && now >= exp {
		return nil, ErrInvalid
	}
	if nbf, ok := claims["nbf"].(float64); ok && now+5 < nbf {
		return nil, ErrInvalid
	}
	return claims, nil
}

// mac computes the HMAC-SHA256 of the input with the secret.
func mac(secret []byte, input string) []byte {
	h := hmac.New(sha256.New, secret)
	h.Write([]byte(input))
	return h.Sum(nil)
}
