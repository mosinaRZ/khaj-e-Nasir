// Package httpx contains the HTTP plumbing: routing with declarative
// permissions, middleware, JSON helpers and OpenAPI generation.
package httpx

import (
	"encoding/json"
	"log/slog"
	"net/http"
	"strconv"
	"time"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
)

// JSON writes v as a JSON response with the given status code.
func JSON(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	if v != nil {
		_ = json.NewEncoder(w).Encode(v)
	}
}

// NoContent writes an empty 204 response.
func NoContent(w http.ResponseWriter) { w.WriteHeader(http.StatusNoContent) }

// Decode reads a JSON request body (max 1 MiB) into v.
func Decode(r *http.Request, v any) error {
	r.Body = http.MaxBytesReader(nil, r.Body, 1<<20)
	if err := json.NewDecoder(r.Body).Decode(v); err != nil {
		return apperr.BadRequest("invalid JSON body: " + err.Error())
	}
	return nil
}

// WriteError renders any error as a JSON error response; unexpected errors
// are logged and reported to the client as a generic 500.
func WriteError(w http.ResponseWriter, r *http.Request, err error) {
	ae, ok := apperr.As(err)
	if !ok {
		slog.Error("unhandled error", "err", err, "path", r.URL.Path, "request_id", authctx.MetaFrom(r.Context()).RequestID)
		ae = apperr.Internal(err)
	}
	JSON(w, ae.Status, map[string]any{"error": ae})
}

// QueryInt reads an integer query parameter clamped to [min, max].
func QueryInt(r *http.Request, key string, def, min, max int) int {
	v, err := strconv.Atoi(r.URL.Query().Get(key))
	if err != nil {
		return def
	}
	if v < min {
		return min
	}
	if v > max {
		return max
	}
	return v
}

// PageParams returns the page (1-based) and limit (1..200) query parameters.
func PageParams(r *http.Request) (int, int) {
	return QueryInt(r, "page", 1, 1, 100000), QueryInt(r, "limit", 50, 1, 200)
}

// QueryTime parses an RFC3339 or YYYY-MM-DD query parameter.
func QueryTime(r *http.Request, key string) (time.Time, bool) {
	s := r.URL.Query().Get(key)
	if s == "" {
		return time.Time{}, false
	}
	if t, err := time.Parse(time.RFC3339, s); err == nil {
		return t.UTC(), true
	}
	if t, err := time.Parse("2006-01-02", s); err == nil {
		return t, true
	}
	return time.Time{}, false
}
