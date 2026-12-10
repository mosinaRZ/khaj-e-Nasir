package sessions

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/httpx"
)

// statusBody is the common body of status-change endpoints.
type statusBody struct {
	Reason string `json:"reason"`
	Fault  string `json:"fault"`
	Notify bool   `json:"notify"`
}

// change applies a status transition and audits it.
func (h *Handler) change(w http.ResponseWriter, r *http.Request, to string, action string) error {
	var in statusBody
	if r.ContentLength > 0 {
		if err := httpx.Decode(r, &in); err != nil {
			return err
		}
	}
	id := r.PathValue("id")
	s, err := h.svc.Transition(r.Context(), id, TransitionInput{To: to, Reason: in.Reason, Fault: in.Fault, Notify: in.Notify})
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), action, "session", id, map[string]any{"to": to, "reason": in.Reason, "fault": in.Fault, "notify": in.Notify})
	httpx.JSON(w, http.StatusOK, s)
	return nil
}

// suspend suspends a session (announced beforehand).
func (h *Handler) suspend(w http.ResponseWriter, r *http.Request) error {
	return h.change(w, r, domain.SessionSuspended, "session.suspend")
}

// resume returns a suspended session to the planned state.
func (h *Handler) resume(w http.ResponseWriter, r *http.Request) error {
	return h.change(w, r, domain.SessionPlanned, "session.resume")
}

// cancel cancels a session.
func (h *Handler) cancel(w http.ResponseWriter, r *http.Request) error {
	return h.change(w, r, domain.SessionCancelled, "session.cancel")
}

// notHeld marks a session as not held (requires fault teacher|institute).
func (h *Handler) notHeld(w http.ResponseWriter, r *http.Request) error {
	return h.change(w, r, domain.SessionNotHeld, "session.not_held")
}

// start marks a session as in progress.
func (h *Handler) start(w http.ResponseWriter, r *http.Request) error {
	return h.change(w, r, domain.SessionInProgress, "session.start")
}

// complete marks a session as held.
func (h *Handler) complete(w http.ResponseWriter, r *http.Request) error {
	return h.change(w, r, domain.SessionHeld, "session.complete")
}
