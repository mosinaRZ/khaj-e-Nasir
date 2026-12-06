package auth

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes authentication endpoints.
type Handler struct{ svc *Service }

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service) *Handler { return &Handler{svc: svc} }

// Routes returns the module's routes. Public routes are rate limited by IP.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "POST", Path: "/v1/auth/otp/request", Summary: "Request a one-time code", Tag: "auth", Public: true, Limit: "auth", Handler: h.requestOTP},
		{Method: "POST", Path: "/v1/auth/activate", Summary: "Activate an account with OTP and set a password", Tag: "auth", Public: true, Limit: "auth", Handler: h.activate},
		{Method: "POST", Path: "/v1/auth/login", Summary: "Login with phone and password", Tag: "auth", Public: true, Limit: "auth", Handler: h.login},
		{Method: "POST", Path: "/v1/auth/login/otp", Summary: "Login with a one-time code", Tag: "auth", Public: true, Limit: "auth", Handler: h.loginOTP},
		{Method: "POST", Path: "/v1/auth/refresh", Summary: "Rotate the refresh token", Tag: "auth", Public: true, Limit: "auth", Handler: h.refresh},
		{Method: "POST", Path: "/v1/auth/password/reset", Summary: "Reset password with OTP", Tag: "auth", Public: true, Limit: "auth", Handler: h.resetPassword},
		{Method: "POST", Path: "/v1/auth/logout", Summary: "Logout the current device", Tag: "auth", Handler: h.logout},
		{Method: "POST", Path: "/v1/auth/password/change", Summary: "Change my password", Tag: "auth", Handler: h.changePassword},
		{Method: "GET", Path: "/v1/auth/devices", Summary: "My logged-in devices", Tag: "auth", Handler: h.devices},
		{Method: "DELETE", Path: "/v1/auth/devices/{id}", Summary: "Log out one of my devices", Tag: "auth", Handler: h.revokeMine},
		{Method: "GET", Path: "/v1/users/{id}/devices", Summary: "Devices of a user", Tag: "auth", Perm: domain.PermDevicesView, Target: httpx.PersonFromPath("id"), Handler: h.userDevices},
		{Method: "DELETE", Path: "/v1/users/{id}/devices/{deviceId}", Summary: "Force-logout a user's device", Tag: "auth", Perm: domain.PermDevicesRevoke, Target: httpx.PersonFromPath("id"), Handler: h.revokeUser},
		{Method: "POST", Path: "/v1/auth/impersonate/{userId}", Summary: "Act as another user (audited)", Tag: "auth", Perm: domain.PermUsersImpersonate, Handler: h.impersonate},
	}
}

// requestOTP sends a one-time code (always answers 204 for unknown phones).
func (h *Handler) requestOTP(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Phone   string `json:"phone"`
		Purpose string `json:"purpose"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := h.svc.RequestOTP(r.Context(), in.Phone, in.Purpose); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// activate completes account activation and logs the user in.
func (h *Handler) activate(w http.ResponseWriter, r *http.Request) error {
	var in ActivateInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	tp, err := h.svc.Activate(r.Context(), in)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, tp)
	return nil
}

// login authenticates with phone and password.
func (h *Handler) login(w http.ResponseWriter, r *http.Request) error {
	var in LoginInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	tp, err := h.svc.LoginPassword(r.Context(), in)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, tp)
	return nil
}

// loginOTP authenticates with a one-time code.
func (h *Handler) loginOTP(w http.ResponseWriter, r *http.Request) error {
	var in OTPLoginInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	tp, err := h.svc.LoginOTP(r.Context(), in)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, tp)
	return nil
}

// refresh rotates the refresh token.
func (h *Handler) refresh(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		RefreshToken string `json:"refreshToken"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	tp, err := h.svc.Refresh(r.Context(), in.RefreshToken)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, tp)
	return nil
}

// resetPassword sets a new password after OTP verification.
func (h *Handler) resetPassword(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Phone       string `json:"phone"`
		OTP         string `json:"otp"`
		NewPassword string `json:"newPassword"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := h.svc.ResetPassword(r.Context(), in.Phone, in.OTP, in.NewPassword); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// principal returns the authenticated principal of the request.
func principal(r *http.Request) (authctx.Principal, error) {
	uid, err := httpx.UserID(r)
	if err != nil {
		return authctx.Principal{}, err
	}
	p, _ := authctx.PrincipalFrom(r.Context())
	p.UserID = uid
	return p, nil
}

// logout revokes the current session.
func (h *Handler) logout(w http.ResponseWriter, r *http.Request) error {
	p, err := principal(r)
	if err != nil {
		return err
	}
	if err := h.svc.Logout(r.Context(), p.UserID, p.SessionID); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// changePassword changes the caller's password.
func (h *Handler) changePassword(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		OldPassword string `json:"oldPassword"`
		NewPassword string `json:"newPassword"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	p, err := principal(r)
	if err != nil {
		return err
	}
	if err := h.svc.ChangePassword(r.Context(), p.UserID, p.SessionID, in.OldPassword, in.NewPassword); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}
