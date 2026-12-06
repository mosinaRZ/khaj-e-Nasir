package config

import "testing"

// TestValidateFailsClosed checks the production defaults of the audit fixes.
func TestValidateFailsClosed(t *testing.T) {
	strong := []byte("0123456789abcdef0123456789abcdef")
	cases := []struct {
		name    string
		cfg     Config
		wantErr bool
	}{
		{"production with explicit origins", Config{Env: "production", JWTSecret: strong, CORSOrigins: []string{"https://app.example.ir"}}, false},
		{"production with a weak secret", Config{Env: "production", JWTSecret: []byte("short")}, true},
		{"production with wildcard CORS", Config{Env: "production", JWTSecret: strong, CORSOrigins: []string{"*"}}, true},
		{"production with the placeholder secret", Config{Env: "production", JWTSecret: []byte("change-me-to-a-random-string-of-at-least-32-bytes")}, true},
		{"unknown environment", Config{Env: "staging", JWTSecret: strong}, true},
		{"development may use the built-in secret and *", Config{Env: "development", CORSOrigins: []string{"*"}}, false},
		{"test environment", Config{Env: "test"}, false},
	}
	for _, c := range cases {
		cfg := c.cfg
		cfg.SMS.Provider = "log" // validate() also checks the SMS provider, which is not under test here
		if err := cfg.validate(); (err != nil) != c.wantErr {
			t.Errorf("%s: err=%v wantErr=%v", c.name, err, c.wantErr)
		}
	}
}

// TestLoadDefaultsAreSafe: with nothing configured the app must refuse to start
// (default environment is production, which needs a real JWT secret).
func TestLoadDefaultsAreSafe(t *testing.T) {
	t.Setenv("APP_ENV", "")
	t.Setenv("JWT_SECRET", "")
	t.Setenv("CORS_ORIGINS", "")
	if _, err := Load(); err == nil {
		t.Fatal("Load must fail without a JWT secret when APP_ENV is not set")
	}
}
