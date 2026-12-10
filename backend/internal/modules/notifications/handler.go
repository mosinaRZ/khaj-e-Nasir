package notifications

import (
	"encoding/json"
	"fmt"
	"net/http"
	"time"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes notification endpoints and the SSE stream.
type Handler struct{ svc *Service }

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service) *Handler { return &Handler{svc: svc} }

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/notifications", Summary: "List my notifications", Tag: "notifications", Handler: h.list},
		{Method: "GET", Path: "/v1/notifications/unread-count", Summary: "Unread notification count", Tag: "notifications", Handler: h.unread},
		{Method: "POST", Path: "/v1/notifications/read-all", Summary: "Mark all notifications read", Tag: "notifications", Handler: h.readAll},
		{Method: "POST", Path: "/v1/notifications/{id}/read", Summary: "Mark a notification read", Tag: "notifications", Handler: h.read},
		{Method: "GET", Path: "/v1/notifications/stream", Summary: "Realtime event stream (SSE)", Tag: "notifications", QueryToken: true, Handler: h.stream},
	}
}

// list returns the caller's notifications.
func (h *Handler) list(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	page, limit := httpx.PageParams(r)
	res, err := h.svc.List(r.Context(), uid, r.URL.Query().Get("unread") == "true", page, limit)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// unread returns the unread counter.
func (h *Handler) unread(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	n, err := h.svc.UnreadCount(r.Context(), uid)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]int64{"unread": n})
	return nil
}

// read marks one notification as read.
func (h *Handler) read(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	if err := h.svc.MarkRead(r.Context(), uid, r.PathValue("id")); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// readAll marks every notification as read.
func (h *Handler) readAll(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	if err := h.svc.MarkAllRead(r.Context(), uid); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// stream keeps an SSE connection open and forwards realtime events.
func (h *Handler) stream(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	flusher, ok := w.(http.Flusher)
	if !ok {
		return apperr.New(http.StatusInternalServerError, "no_streaming", "streaming is not supported")
	}
	ch, cancel := h.svc.hub.Subscribe(uid)
	defer cancel()
	hd := w.Header()
	hd.Set("Content-Type", "text/event-stream")
	hd.Set("Cache-Control", "no-cache")
	hd.Set("Connection", "keep-alive")
	hd.Set("X-Accel-Buffering", "no")
	fmt.Fprint(w, ": connected\n\n")
	flusher.Flush()
	ping := time.NewTicker(25 * time.Second)
	defer ping.Stop()
	for {
		select {
		case <-r.Context().Done():
			return nil
		case e := <-ch:
			b, _ := json.Marshal(e.Data)
			fmt.Fprintf(w, "event: %s\ndata: %s\n\n", e.Type, b)
			flusher.Flush()
		case <-ping.C:
			fmt.Fprint(w, ": ping\n\n")
			flusher.Flush()
		}
	}
}
