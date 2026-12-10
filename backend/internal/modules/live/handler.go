package live

import (
	"io"
	"net/http"
	"strings"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/livekit"
)

// Handler exposes live-class endpoints.
type Handler struct {
	svc           *Service
	lk            *livekit.Client
	authz         authctx.Authorizer
	audit         *audit.Service
	sessionTarget httpx.TargetFunc
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, lk *livekit.Client, authz authctx.Authorizer, a *audit.Service, sessionTarget httpx.TargetFunc) *Handler {
	return &Handler{svc: svc, lk: lk, authz: authz, audit: a, sessionTarget: sessionTarget}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "POST", Path: "/v1/sessions/{id}/live/join", Summary: "Get a token to join the live room", Tag: "live", Handler: h.join},
		{Method: "POST", Path: "/v1/sessions/{id}/live/end", Summary: "End the live class", Tag: "live", Perm: domain.PermLiveHost, Target: h.sessionTarget, Handler: h.end},
		{Method: "POST", Path: "/v1/sessions/{id}/live/kick", Summary: "Remove a participant", Tag: "live", Perm: domain.PermLiveModerate, Target: h.sessionTarget, Handler: h.kick},
		{Method: "POST", Path: "/v1/sessions/{id}/live/mute", Summary: "Mute a participant's track", Tag: "live", Perm: domain.PermLiveModerate, Target: h.sessionTarget, Handler: h.mute},
		{Method: "POST", Path: "/v1/bans", Summary: "Ban a user from live sessions / exams", Tag: "live", Handler: h.createBan},
		{Method: "GET", Path: "/v1/bans", Summary: "List bans", Tag: "live", Perm: domain.PermLiveBan, Handler: h.listBans},
		{Method: "DELETE", Path: "/v1/bans/{id}", Summary: "Lift a ban", Tag: "live", Handler: h.revokeBan},
		{Method: "POST", Path: "/v1/live/webhook", Summary: "LiveKit webhook receiver", Tag: "live", Public: true, Handler: h.webhook},
	}
}

// join issues a token: hosts need live.host, participants live.join (course scope).
func (h *Handler) join(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	target, err := h.sessionTarget(r)
	if err != nil {
		return err
	}
	host := httpx.Allowed(r.Context(), h.authz, domain.PermLiveHost, target)
	if !host {
		if err := httpx.Require(r.Context(), h.authz, domain.PermLiveJoin, target); err != nil {
			return err
		}
	}
	res, err := h.svc.Join(r.Context(), r.PathValue("id"), uid, host)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// end closes the room and marks the session as held.
func (h *Handler) end(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.End(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "live.end", "session", r.PathValue("id"), nil)
	httpx.NoContent(w)
	return nil
}

// kick removes a participant from the room.
func (h *Handler) kick(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		UserID string `json:"userId"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := h.svc.Kick(r.Context(), r.PathValue("id"), in.UserID); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "live.kick", "session", r.PathValue("id"), map[string]any{"userId": in.UserID})
	httpx.NoContent(w)
	return nil
}

// mute mutes or unmutes a published track.
func (h *Handler) mute(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		UserID   string `json:"userId"`
		TrackSid string `json:"trackSid"`
		Muted    bool   `json:"muted"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := h.svc.Mute(r.Context(), r.PathValue("id"), in.UserID, in.TrackSid, in.Muted); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// webhook receives LiveKit events (authenticated by the signed Authorization token).
func (h *Handler) webhook(w http.ResponseWriter, r *http.Request) error {
	if !h.lk.Enabled() {
		return apperr.New(503, "livekit_disabled", "the live-class server is not configured")
	}
	body, err := io.ReadAll(io.LimitReader(r.Body, 1<<20))
	if err != nil {
		return apperr.BadRequest("cannot read body")
	}
	token := strings.TrimPrefix(r.Header.Get("Authorization"), "Bearer ")
	ev, err := h.lk.VerifyWebhook(token, body)
	if err != nil {
		return apperr.Unauthorized("invalid webhook signature")
	}
	if err := h.svc.HandleWebhook(r.Context(), ev); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}
