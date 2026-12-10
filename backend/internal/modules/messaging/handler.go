package messaging

import (
	"net/http"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes messaging endpoints.
type Handler struct {
	svc   *Service
	authz authctx.Authorizer
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer) *Handler {
	return &Handler{svc: svc, authz: authz}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "POST", Path: "/v1/conversations", Summary: "Start a conversation (first message)", Tag: "messaging", Handler: h.start},
		{Method: "GET", Path: "/v1/conversations", Summary: "My conversations with unread counts", Tag: "messaging", Handler: h.list},
		{Method: "GET", Path: "/v1/conversations/{id}/messages", Summary: "Messages of a conversation", Tag: "messaging", Handler: h.messages},
		{Method: "POST", Path: "/v1/conversations/{id}/messages", Summary: "Send a message", Tag: "messaging", Handler: h.send},
		{Method: "POST", Path: "/v1/conversations/{id}/read", Summary: "Mark a conversation as read", Tag: "messaging", Handler: h.read},
		{Method: "GET", Path: "/v1/admin/conversations/{id}/messages", Summary: "Read a conversation for moderation", Tag: "messaging", Perm: domain.PermChatModerate, Handler: h.adminMessages},
	}
}

// start opens a conversation. chat.start_any holders (scoped to the target
// person) may write to anyone they manage; others only to teachers/managers.
func (h *Handler) start(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		ToUserID   string `json:"toUserId"`
		OnBehalfOf string `json:"onBehalfOf"`
		Body       string `json:"body"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	unrestricted := httpx.Allowed(r.Context(), h.authz, domain.PermChatStartAny, authctx.Person(in.ToUserID))
	if !unrestricted {
		if err := httpx.Require(r.Context(), h.authz, domain.PermChatStartStaff, authctx.Org()); err != nil {
			return err
		}
	}
	conv, msg, err := h.svc.Start(r.Context(), uid, in.ToUserID, in.OnBehalfOf, in.Body, unrestricted)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusCreated, map[string]any{"conversation": conv, "message": msg})
	return nil
}

// list returns the caller's conversations.
func (h *Handler) list(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	items, err := h.svc.ListConversations(r.Context(), uid, httpx.QueryInt(r, "limit", 50, 1, 200))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": items})
	return nil
}

// messages returns a page of messages (?before=<RFC3339>&limit=).
func (h *Handler) messages(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	before, _ := httpx.QueryTime(r, "before")
	items, err := h.svc.Messages(r.Context(), r.PathValue("id"), uid, before, httpx.QueryInt(r, "limit", 50, 1, 200))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": items, "generatedAt": time.Now().UTC()})
	return nil
}

// send posts a message in a conversation.
func (h *Handler) send(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Body string `json:"body"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	m, err := h.svc.Send(r.Context(), r.PathValue("id"), uid, in.Body)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusCreated, m)
	return nil
}

// read marks the conversation as read for the caller.
func (h *Handler) read(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	if err := h.svc.MarkRead(r.Context(), r.PathValue("id"), uid); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// adminMessages lets moderators read any conversation.
func (h *Handler) adminMessages(w http.ResponseWriter, r *http.Request) error {
	before, _ := httpx.QueryTime(r, "before")
	items, err := h.svc.AdminMessages(r.Context(), r.PathValue("id"), before, httpx.QueryInt(r, "limit", 100, 1, 500))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": items})
	return nil
}
