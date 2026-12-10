// Package apperr defines the application error type shared by all layers.
// Services return *apperr.Error values; the HTTP layer renders them as JSON
// with a stable machine-readable code (clients localise by code).
package apperr

import (
	"errors"
	"fmt"
	"net/http"
)

// Error is an error that carries an HTTP status and a stable code.
type Error struct {
	Status  int    `json:"-"`
	Code    string `json:"code"`
	Message string `json:"message"`
	Details any    `json:"details,omitempty"`
}

// Error implements the error interface.
func (e *Error) Error() string { return fmt.Sprintf("%s: %s", e.Code, e.Message) }

// New creates an error with an explicit status, code and message.
func New(status int, code, msg string) *Error {
	return &Error{Status: status, Code: code, Message: msg}
}

// WithCode returns a copy of the error with a different code.
func (e *Error) WithCode(code string) *Error {
	c := *e
	c.Code = code
	return &c
}

// WithDetails returns a copy of the error carrying structured details.
func (e *Error) WithDetails(d any) *Error {
	c := *e
	c.Details = d
	return &c
}

// BadRequest is a malformed-request error (400).
func BadRequest(msg string) *Error { return New(http.StatusBadRequest, "bad_request", msg) }

// Validation is a semantic validation error (422).
func Validation(msg string) *Error {
	return New(http.StatusUnprocessableEntity, "validation_failed", msg)
}

// Unauthorized means authentication is missing or invalid (401).
func Unauthorized(msg string) *Error { return New(http.StatusUnauthorized, "unauthorized", msg) }

// Forbidden means the caller lacks permission (403).
func Forbidden(msg string) *Error { return New(http.StatusForbidden, "forbidden", msg) }

// NotFound means the requested entity does not exist (404).
func NotFound(what string) *Error { return New(http.StatusNotFound, "not_found", what+" not found") }

// Conflict means the request conflicts with current state (409).
func Conflict(msg string) *Error { return New(http.StatusConflict, "conflict", msg) }

// TooMany means a rate limit was exceeded (429).
func TooMany(msg string) *Error { return New(http.StatusTooManyRequests, "rate_limited", msg) }

// Upgrade means the client app version is too old (426).
func Upgrade(msg string) *Error { return New(http.StatusUpgradeRequired, "upgrade_required", msg) }

// Internal wraps an unexpected error; the cause is never exposed to clients.
func Internal(err error) *Error {
	_ = err
	return New(http.StatusInternalServerError, "internal", "internal server error")
}

// As extracts an *Error from err if one is present in the chain.
func As(err error) (*Error, bool) {
	var e *Error
	if errors.As(err, &e) {
		return e, true
	}
	return nil, false
}

// Is reports whether err carries the given error code.
func Is(err error, code string) bool {
	e, ok := As(err)
	return ok && e.Code == code
}
