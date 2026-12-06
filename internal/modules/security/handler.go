package security

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes security endpoints.
type Handler struct {
	svc   *Service
	audit *audit.Service
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, a *audit.Service) *Handler { return &Handler{svc: svc, audit: a} }

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/security/dashboard", Summary: "Security dashboard", Tag: "security", Perm: domain.PermSecurityView, Handler: h.dashboard},
		{Method: "GET", Path: "/v1/security/sessions", Summary: "Active sessions of all users", Tag: "security", Perm: domain.PermSecurityView, Handler: h.sessions},
		{Method: "POST", Path: "/v1/security/sessions/{id}/revoke", Summary: "Force-logout a session", Tag: "security", Perm: domain.PermSecurityRevoke, Handler: h.revoke},
		{Method: "POST", Path: "/v1/security/unlock/{userId}", Summary: "Unlock a locked account", Tag: "security", Perm: domain.PermSecurityUnlock, Handler: h.unlock},
		{Method: "GET", Path: "/v1/security/login-events", Summary: "Login attempts", Tag: "security", Perm: domain.PermSecurityView, Handler: h.loginEvents},
	}
}

// dashboard returns the security overview.
func (h *Handler) dashboard(w http.ResponseWriter, r *http.Request) error {
	d, err := h.svc.Build(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, d)
	return nil
}

// sessions lists active sessions (?userId=).
func (h *Handler) sessions(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ActiveSessions(r.Context(), r.URL.Query().Get("userId"), httpx.QueryInt(r, "limit", 100, 1, 500))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// revoke force-logs-out a session and audits it.
func (h *Handler) revoke(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.RevokeSession(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "security.session_revoke", "session", r.PathValue("id"), nil)
	httpx.NoContent(w)
	return nil
}

// unlock clears an account lockout and audits it.
func (h *Handler) unlock(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.Unlock(r.Context(), r.PathValue("userId")); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "security.unlock", "user", r.PathValue("userId"), nil)
	httpx.NoContent(w)
	return nil
}

// loginEvents lists login attempts (?success=true|false&phone=).
func (h *Handler) loginEvents(w http.ResponseWriter, r *http.Request) error {
	var success *bool
	switch r.URL.Query().Get("success") {
	case "true":
		t := true
		success = &t
	case "false":
		f := false
		success = &f
	}
	page, limit := httpx.PageParams(r)
	res, err := h.svc.LoginEvents(r.Context(), success, r.URL.Query().Get("phone"), page, limit)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}
