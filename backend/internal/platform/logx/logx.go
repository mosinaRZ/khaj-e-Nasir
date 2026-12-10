// Package logx holds tiny logging helpers for best-effort side effects whose
// failure must not fail the request but must not vanish either.
package logx

import "log/slog"

// IfErr logs err at warning level with the given message and attributes when
// err is not nil. It is meant for notifications, cleanups and bookkeeping that
// are allowed to fail without aborting the main operation.
func IfErr(err error, msg string, attrs ...any) {
	if err == nil {
		return
	}
	slog.Warn(msg, append(attrs, "err", err)...)
}
