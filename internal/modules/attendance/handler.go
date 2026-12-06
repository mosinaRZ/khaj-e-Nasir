package attendance

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes attendance endpoints.
type Handler struct {
	svc   *Service
	authz authctx.Authorizer
	audit *audit.Service
	// sessionTarget resolves /v1/sessions/{id} to its course for permission checks.
	sessionTarget httpx.TargetFunc
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer, a *audit.Service, sessionTarget httpx.TargetFunc) *Handler {
	return &Handler{svc: svc, authz: authz, audit: a, sessionTarget: sessionTarget}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "PUT", Path: "/v1/sessions/{id}/attendance", Summary: "Record attendance for a session", Tag: "attendance", Perm: domain.PermAttendanceRecord, Target: h.sessionTarget, Handler: h.record},
		{Method: "GET", Path: "/v1/sessions/{id}/attendance", Summary: "Class roster with attendance", Tag: "attendance", Perm: domain.PermAttendanceRecord, Target: h.sessionTarget, Handler: h.roster},
		{Method: "GET", Path: "/v1/students/{id}/attendance", Summary: "A student's attendance and statistics", Tag: "attendance", Perm: domain.PermAttendanceView, Target: httpx.PersonFromPath("id"), Handler: h.student},
		{Method: "POST", Path: "/v1/sessions/{id}/absence-notice", Summary: "File an \"I will be absent\" notice", Tag: "attendance", Handler: h.createNotice},
		{Method: "DELETE", Path: "/v1/sessions/{id}/absence-notice/{studentId}", Summary: "Withdraw an absence notice", Tag: "attendance", Handler: h.deleteNotice},
		{Method: "GET", Path: "/v1/sessions/{id}/absence-notices", Summary: "List absence notices of a session", Tag: "attendance", Perm: domain.PermAbsenceNotices, Target: h.sessionTarget, Handler: h.listNotices},
	}
}

// record stores attendance entries; every change is audited (before/after).
func (h *Handler) record(w http.ResponseWriter, r *http.Request) error {
	var in RecordInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if len(in.Entries) == 0 || len(in.Entries) > 300 {
		return apperr.Validation("entries must contain between 1 and 300 items")
	}
	uid, _ := httpx.UserID(r)
	target, err := h.sessionTarget(r)
	if err != nil {
		return err
	}
	canEdit := httpx.Allowed(r.Context(), h.authz, domain.PermAttendanceEdit, target)
	res, changes, err := h.svc.Record(r.Context(), r.PathValue("id"), in, uid, canEdit)
	if err != nil {
		return err
	}
	for _, c := range changes {
		action := "attendance.create"
		if c.Before != nil {
			action = "attendance.update"
		}
		h.audit.Record(r.Context(), action, "attendance", c.After.ID, c.Before, c.After)
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// roster returns every course member with their attendance for the session.
func (h *Handler) roster(w http.ResponseWriter, r *http.Request) error {
	rows, err := h.svc.Roster(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": rows})
	return nil
}

// student returns a student's attendance records and statistics (?courseId=).
func (h *Handler) student(w http.ResponseWriter, r *http.Request) error {
	st, recs, err := h.svc.StudentStats(r.Context(), r.PathValue("id"), r.URL.Query().Get("courseId"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"stats": st, "items": recs})
	return nil
}
