// Package config loads the application configuration from environment
// variables (12-factor style). See .env.example for the full list.
package config

import (
	"errors"
	"fmt"
	"os"
	"strconv"
	"strings"
	"time"
)

// Config is the complete runtime configuration.
type Config struct {
	Env           string
	HTTPAddr      string
	PublicBaseURL string
	CORSOrigins   []string
	TrustProxy    bool
	ExposeDocs    bool

	MongoURI string
	MongoDB  string

	JWTSecret       []byte
	AccessTTL       time.Duration
	RefreshTTL      time.Duration
	ImpersonateTTL  time.Duration
	OTPTTL          time.Duration
	OTPMaxAttempts  int
	AppVersionLabel string

	SMS     SMSConfig
	LiveKit LiveKitConfig
	Storage StorageConfig
}

// SMSConfig configures the SMS provider.
type SMSConfig struct {
	Provider   string // "log" (development) or "arta"
	BaseURL    string
	APIKey     string
	SenderLine string
	PatternURL string
}

// LiveKitConfig configures the LiveKit integration.
type LiveKitConfig struct {
	URL          string
	APIURL       string
	Key          string
	Secret       string
	EgressPreset string
	EgressDir    string // output directory path as seen by the egress container
}

// StorageConfig configures local file storage locations.
type StorageConfig struct {
	UploadsDir    string
	RecordingsDir string // directory (as seen by this server) where egress writes files
}

// Load reads and validates the configuration from the environment.
func Load() (*Config, error) {
	c := &Config{
		Env:             env("APP_ENV", "development"),
		HTTPAddr:        env("HTTP_ADDR", ":8080"),
		PublicBaseURL:   env("PUBLIC_BASE_URL", "http://localhost:8080"),
		CORSOrigins:     splitList(env("CORS_ORIGINS", "*")),
		TrustProxy:      envBool("TRUST_PROXY", false),
		ExposeDocs:      envBool("EXPOSE_DOCS", true),
		MongoURI:        env("MONGO_URI", "mongodb://localhost:27017/?replicaSet=rs0"),
		MongoDB:         env("MONGO_DB", "khajenasir"),
		JWTSecret:       []byte(env("JWT_SECRET", "")),
		AccessTTL:       envDuration("ACCESS_TTL", 15*time.Minute),
		RefreshTTL:      envDuration("REFRESH_TTL", 30*24*time.Hour),
		ImpersonateTTL:  envDuration("IMPERSONATE_TTL", 30*time.Minute),
		OTPTTL:          envDuration("OTP_TTL", 2*time.Minute),
		OTPMaxAttempts:  envInt("OTP_MAX_ATTEMPTS", 5),
		AppVersionLabel: env("API_VERSION", "1.0.0"),
		SMS: SMSConfig{
			Provider:   env("SMS_PROVIDER", "log"),
			BaseURL:    env("SMS_BASE_URL", ""),
			APIKey:     env("SMS_API_KEY", ""),
			SenderLine: env("SMS_SENDER_LINE", ""),
			PatternURL: env("SMS_PATTERN_URL", ""),
		},
		LiveKit: LiveKitConfig{
			URL:          env("LIVEKIT_URL", "ws://localhost:7880"),
			APIURL:       env("LIVEKIT_API_URL", "http://localhost:7880"),
			Key:          env("LIVEKIT_API_KEY", ""),
			Secret:       env("LIVEKIT_API_SECRET", ""),
			EgressPreset: env("LIVEKIT_EGRESS_PRESET", "H264_720P_30"),
			EgressDir:    env("LIVEKIT_EGRESS_DIR", "/out"),
		},
		Storage: StorageConfig{
			UploadsDir:    env("UPLOADS_DIR", "./data/uploads"),
			RecordingsDir: env("RECORDINGS_DIR", "./data/recordings"),
		},
	}
	return c, c.validate()
}

// IsProd reports whether the app runs in production mode.
func (c *Config) IsProd() bool { return c.Env == "production" }

// validate rejects unsafe configurations (notably weak JWT secrets in production).
func (c *Config) validate() error {
	if len(c.JWTSecret) < 32 {
		if c.IsProd() {
			return errors.New("JWT_SECRET must be at least 32 bytes in production")
		}
		c.JWTSecret = []byte("dev-only-insecure-secret-change-me-0123456789")
	}
	if c.SMS.Provider != "log" && c.SMS.Provider != "arta" {
		return fmt.Errorf("unknown SMS_PROVIDER %q", c.SMS.Provider)
	}
	return nil
}

// env returns the environment variable or a default.
func env(key, def string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return def
}

// envInt parses an integer environment variable.
func envInt(key string, def int) int {
	if v, err := strconv.Atoi(os.Getenv(key)); err == nil {
		return v
	}
	return def
}

// envBool parses a boolean environment variable.
func envBool(key string, def bool) bool {
	if v, err := strconv.ParseBool(os.Getenv(key)); err == nil {
		return v
	}
	return def
}

// envDuration parses a duration environment variable such as "15m".
func envDuration(key string, def time.Duration) time.Duration {
	if v, err := time.ParseDuration(os.Getenv(key)); err == nil {
		return v
	}
	return def
}

// splitList splits a comma-separated list, trimming blanks.
func splitList(s string) []string {
	var out []string
	for _, p := range strings.Split(s, ",") {
		if p = strings.TrimSpace(p); p != "" {
			out = append(out, p)
		}
	}
	return out
}
