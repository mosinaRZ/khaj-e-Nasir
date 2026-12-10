package auth

import (
	"net/http"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// devices lists the caller's logged-in devices.
func (h *Handler) devices(w http.ResponseWriter, r *http.Request) error {
	p, err := principal(r)
	if err != nil {
		return err
	}
	list, err := h.svc.ListDevices(r.Context(), p.UserID, p.SessionID)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// revokeMine logs out one of the caller's own devices.
func (h *Handler) revokeMine(w http.ResponseWriter, r *http.Request) error {
	p, err := principal(r)
	if err != nil {
		return err
	}
	if err := h.svc.RevokeDevice(r.Context(), p.UserID, r.PathValue("id"), "user_revoked"); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// userDevices lists another user's devices (devices.view).
func (h *Handler) userDevices(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListDevices(r.Context(), r.PathValue("id"), "")
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// revokeUser force-logs-out another user's device (devices.revoke).
func (h *Handler) revokeUser(w http.ResponseWriter, r *http.Request) error {
	uid := r.PathValue("id")
	if err := h.svc.RevokeDevice(r.Context(), uid, r.PathValue("deviceId"), "admin_revoked"); err != nil {
		return err
	}
	h.svc.audit.RecordMeta(r.Context(), "auth.device_revoke", "user", uid, map[string]any{"deviceId": r.PathValue("deviceId")})
	httpx.NoContent(w)
	return nil
}

// impersonate issues a short-lived token acting as another user.
func (h *Handler) impersonate(w http.ResponseWriter, r *http.Request) error {
	p, err := principal(r)
	if err != nil {
		return err
	}
	if p.ImpersonatorID != "" {
		return apperr.Forbidden("an impersonation session cannot start another impersonation").WithCode("impersonation_chain")
	}
	tp, err := h.svc.Impersonate(r.Context(), p.UserID, r.PathValue("userId"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, tp)
	return nil
}
