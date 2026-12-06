package livekit

import (
	"crypto/sha256"
	"encoding/base64"
	"encoding/json"
	"errors"
	"strconv"

	"khajenasir-man/internal/pkg/jwtx"
)

// FlexInt64 decodes an int64 that protobuf-JSON may encode as a string.
type FlexInt64 int64

// UnmarshalJSON accepts both numeric and string-encoded integers.
func (f *FlexInt64) UnmarshalJSON(b []byte) error {
	s := string(b)
	if len(s) > 1 && s[0] == '"' {
		s = s[1 : len(s)-1]
	}
	if s == "" || s == "null" {
		*f = 0
		return nil
	}
	v, err := strconv.ParseInt(s, 10, 64)
	if err != nil {
		return err
	}
	*f = FlexInt64(v)
	return nil
}

// WebhookEvent is the subset of a LiveKit webhook payload used by the backend.
type WebhookEvent struct {
	Event string `json:"event"`
	Room  struct {
		Name string `json:"name"`
	} `json:"room"`
	Participant struct {
		Sid      string `json:"sid"`
		Identity string `json:"identity"`
	} `json:"participant"`
	EgressInfo struct {
		EgressID    string `json:"egressId"`
		RoomName    string `json:"roomName"`
		Status      string `json:"status"`
		Error       string `json:"error"`
		FileResults []struct {
			Filename string    `json:"filename"`
			Size     FlexInt64 `json:"size"`
			Duration FlexInt64 `json:"duration"` // nanoseconds
		} `json:"fileResults"`
	} `json:"egressInfo"`
}

// VerifyWebhook authenticates a webhook request (signed JWT whose sha256
// claim must match the body) and decodes the event.
func (c *Client) VerifyWebhook(authHeader string, body []byte) (*WebhookEvent, error) {
	claims, err := jwtx.Verify([]byte(c.Secret), authHeader)
	if err != nil {
		return nil, err
	}
	sum := sha256.Sum256(body)
	want, _ := claims["sha256"].(string)
	if want != base64.StdEncoding.EncodeToString(sum[:]) && want != base64.RawURLEncoding.EncodeToString(sum[:]) {
		return nil, errors.New("webhook body hash mismatch")
	}
	var ev WebhookEvent
	if err := json.Unmarshal(body, &ev); err != nil {
		return nil, err
	}
	return &ev, nil
}
