// Package livekit is a dependency-free adapter for a self-hosted LiveKit
// server: it signs join tokens, calls the server (Twirp/JSON) API for
// moderation and room-composite recording, and verifies webhooks.
//
// NOTE: JSON field names follow the LiveKit protobuf definitions. Verify
// them against the LiveKit version you deploy (see README).
package livekit

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"time"

	"khajenasir-man/internal/pkg/jwtx"
)

// Client talks to one LiveKit deployment.
type Client struct {
	URL          string // WebSocket URL handed to clients (wss://...)
	APIURL       string // HTTP(S) base URL for server API calls
	Key          string
	Secret       string
	EgressPreset string
	http         *http.Client
}

// Grant lists the capabilities embedded in a join token.
type Grant struct {
	Room           string
	CanPublish     bool
	CanSubscribe   bool
	CanPublishData bool
	RoomAdmin      bool
}

// New creates a client with sane HTTP timeouts.
func New(url, apiURL, key, secret, preset string) *Client {
	return &Client{URL: url, APIURL: apiURL, Key: key, Secret: secret, EgressPreset: preset,
		http: &http.Client{Timeout: 15 * time.Second}}
}

// Enabled reports whether the LiveKit credentials are configured.
func (c *Client) Enabled() bool { return c.Key != "" && c.Secret != "" }

// JoinToken signs an access token that lets identity join the grant's room.
func (c *Client) JoinToken(identity, name string, g Grant, ttl time.Duration) (string, error) {
	now := time.Now()
	return jwtx.Sign([]byte(c.Secret), map[string]any{
		"iss":  c.Key,
		"sub":  identity,
		"name": name,
		"nbf":  now.Add(-10 * time.Second).Unix(),
		"exp":  now.Add(ttl).Unix(),
		"video": map[string]any{
			"room":           g.Room,
			"roomJoin":       true,
			"canPublish":     g.CanPublish,
			"canSubscribe":   g.CanSubscribe,
			"canPublishData": g.CanPublishData,
			"roomAdmin":      g.RoomAdmin,
		},
	})
}

// serverToken signs a short-lived token for server API calls.
func (c *Client) serverToken(video map[string]any) (string, error) {
	now := time.Now()
	return jwtx.Sign([]byte(c.Secret), map[string]any{
		"iss": c.Key, "sub": "backend", "nbf": now.Add(-10 * time.Second).Unix(),
		"exp": now.Add(5 * time.Minute).Unix(), "video": video,
	})
}

// call performs a Twirp JSON request against a LiveKit service method.
func (c *Client) call(ctx context.Context, service, method string, grant map[string]any, body, out any) error {
	tok, err := c.serverToken(grant)
	if err != nil {
		return err
	}
	payload, err := json.Marshal(body)
	if err != nil {
		return err
	}
	url := fmt.Sprintf("%s/twirp/livekit.%s/%s", c.APIURL, service, method)
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(payload))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Authorization", "Bearer "+tok)
	resp, err := c.http.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	raw, _ := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	if resp.StatusCode >= 300 {
		return fmt.Errorf("livekit %s/%s: status %d: %s", service, method, resp.StatusCode, string(raw))
	}
	if out != nil {
		return json.Unmarshal(raw, out)
	}
	return nil
}

// RemoveParticipant disconnects a participant from a room.
func (c *Client) RemoveParticipant(ctx context.Context, room, identity string) error {
	return c.call(ctx, "RoomService", "RemoveParticipant",
		map[string]any{"roomAdmin": true, "room": room},
		map[string]any{"room": room, "identity": identity}, nil)
}

// MutePublishedTrack mutes or unmutes one published track of a participant.
func (c *Client) MutePublishedTrack(ctx context.Context, room, identity, trackSid string, muted bool) error {
	return c.call(ctx, "RoomService", "MutePublishedTrack",
		map[string]any{"roomAdmin": true, "room": room},
		map[string]any{"room": room, "identity": identity, "track_sid": trackSid, "muted": muted}, nil)
}

// DeleteRoom closes a room and disconnects everyone in it.
func (c *Client) DeleteRoom(ctx context.Context, room string) error {
	return c.call(ctx, "RoomService", "DeleteRoom",
		map[string]any{"roomCreate": true},
		map[string]any{"room": room}, nil)
}

// StartRoomCompositeEgress starts recording the whole room into an MP4 file.
// filepath is interpreted inside the egress container's output directory.
func (c *Client) StartRoomCompositeEgress(ctx context.Context, room, filepath string) (string, error) {
	body := map[string]any{
		"room_name": room,
		"layout":    "speaker",
		"preset":    c.EgressPreset,
		"file_outputs": []map[string]any{
			{"file_type": "MP4", "filepath": filepath},
		},
	}
	var out struct {
		EgressID string `json:"egressId"`
		Alt      string `json:"egress_id"`
	}
	if err := c.call(ctx, "Egress", "StartRoomCompositeEgress", map[string]any{"roomRecord": true}, body, &out); err != nil {
		return "", err
	}
	if out.EgressID != "" {
		return out.EgressID, nil
	}
	return out.Alt, nil
}

// StopEgress stops a running egress (recording).
func (c *Client) StopEgress(ctx context.Context, egressID string) error {
	return c.call(ctx, "Egress", "StopEgress",
		map[string]any{"roomRecord": true},
		map[string]any{"egress_id": egressID}, nil)
}
