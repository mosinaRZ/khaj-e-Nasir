// Package sms queues and delivers SMS messages through a pluggable provider
// (Arta in production, a logging provider in development). Service SMS
// (OTP, attendance, reminders) and promotional SMS are kept separate.
package sms

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"time"

	"khajenasir-man/internal/config"
)

// Provider delivers messages to the SMS gateway.
type Provider interface {
	// SendText sends a free-form message and returns the provider message ID.
	SendText(ctx context.Context, to, text string) (string, error)
	// SendPattern sends a pre-approved provider template (used for OTP).
	SendPattern(ctx context.Context, to, templateID string, params map[string]string) (string, error)
}

// NewProvider builds the provider selected by configuration.
func NewProvider(cfg config.SMSConfig, log *slog.Logger) Provider {
	if cfg.Provider == "arta" {
		return &ArtaProvider{cfg: cfg, http: &http.Client{Timeout: 15 * time.Second}}
	}
	return &LogProvider{log: log}
}

// LogProvider only logs messages (development and tests).
type LogProvider struct{ log *slog.Logger }

// SendText logs the message instead of sending it.
func (p *LogProvider) SendText(_ context.Context, to, text string) (string, error) {
	p.log.Info("sms (log provider)", "to", to, "text", text)
	return "log-" + to, nil
}

// SendPattern logs the pattern parameters instead of sending them.
func (p *LogProvider) SendPattern(_ context.Context, to, templateID string, params map[string]string) (string, error) {
	p.log.Info("sms pattern (log provider)", "to", to, "template", templateID, "params", params)
	return "log-" + to, nil
}

// ArtaProvider talks to the Arta SMS gateway over HTTPS/JSON.
//
// IMPORTANT: the request/response shapes below are a generic, configurable
// JSON adapter. Arta's official API documentation was not available while
// writing this code, so adapt the two request builders (and the response
// field names) to the contract in your Arta panel before production use.
type ArtaProvider struct {
	cfg  config.SMSConfig
	http *http.Client
}

// SendText posts a plain-text message to the configured endpoint.
func (p *ArtaProvider) SendText(ctx context.Context, to, text string) (string, error) {
	return p.post(ctx, p.cfg.BaseURL, map[string]any{"sender": p.cfg.SenderLine, "to": to, "message": text})
}

// SendPattern posts a pattern (template) message to the pattern endpoint.
func (p *ArtaProvider) SendPattern(ctx context.Context, to, templateID string, params map[string]string) (string, error) {
	url := p.cfg.PatternURL
	if url == "" {
		url = p.cfg.BaseURL
	}
	return p.post(ctx, url, map[string]any{"sender": p.cfg.SenderLine, "to": to, "templateId": templateID, "params": params})
}

// post performs the HTTP call and extracts a message ID from the response.
func (p *ArtaProvider) post(ctx context.Context, url string, body map[string]any) (string, error) {
	if url == "" || p.cfg.APIKey == "" {
		return "", fmt.Errorf("arta provider is not configured (SMS_BASE_URL / SMS_API_KEY)")
	}
	payload, _ := json.Marshal(body)
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(payload))
	if err != nil {
		return "", err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Authorization", "Bearer "+p.cfg.APIKey)
	resp, err := p.http.Do(req)
	if err != nil {
		return "", err
	}
	defer resp.Body.Close()
	raw, _ := io.ReadAll(io.LimitReader(resp.Body, 1<<16))
	if resp.StatusCode >= 300 {
		return "", fmt.Errorf("sms gateway status %d: %s", resp.StatusCode, string(raw))
	}
	var out struct {
		ID        any `json:"id"`
		MessageID any `json:"messageId"`
	}
	_ = json.Unmarshal(raw, &out)
	if out.ID != nil {
		return fmt.Sprint(out.ID), nil
	}
	return fmt.Sprint(out.MessageID), nil
}
