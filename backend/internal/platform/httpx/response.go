// Package httpx contains the HTTP plumbing: routing with declarative
// permissions, middleware, JSON helpers and OpenAPI generation.
package httpx

import (
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"strconv"
	"strings"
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

// Decode reads a JSON request body (max 1 MiB) into v. Unknown fields are
// rejected (a typo in a field name must not be silently ignored), exactly one
// JSON value is allowed, and the decoder's internal message is never sent to
// the client; only a short, stable description is.
func Decode(r *http.Request, v any) error {
	r.Body = http.MaxBytesReader(nil, r.Body, 1<<20)
	dec := json.NewDecoder(r.Body)
	dec.DisallowUnknownFields()
	if err := dec.Decode(v); err != nil {
		return apperr.BadRequest(decodeMessage(err))
	}
	if dec.More() {
		return apperr.BadRequest("request body must contain a single JSON value")
	}
	return nil
}

// decodeMessage maps a decoder error to a message that reveals no internals.
func decodeMessage(err error) string {
	var syn *json.SyntaxError
	var typ *json.UnmarshalTypeError
	var mbe *http.MaxBytesError
	switch {
	case errors.Is(err, io.EOF):
		return "request body is empty"
	case errors.As(err, &mbe):
		return "request body is too large"
	case errors.As(err, &syn), errors.Is(err, io.ErrUnexpectedEOF):
		return "request body is not valid JSON"
	case errors.As(err, &typ):
		if typ.Field != "" {
			return "field " + typ.Field + " has the wrong type"
		}
		return "request body has a value of the wrong type"
	case strings.HasPrefix(err.Error(), "json: unknown field"):
		return "request body contains an unknown field"
	}
	return "invalid request body"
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

// maxSkip is the largest number of rows a paginated query may skip; deep
// offsets are expensive for MongoDB and are a cheap way to load the database.
const maxSkip = 100000 // mirrors mongox.MaxSkip

// PageParams returns the page (1-based) and limit (1..200) query parameters.
// The page is capped so that (page-1)*limit never exceeds maxSkip.
func PageParams(r *http.Request) (int, int) {
	limit := QueryInt(r, "limit", 50, 1, 200)
	maxPage := maxSkip/limit + 1
	return QueryInt(r, "page", 1, 1, maxPage), limit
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
