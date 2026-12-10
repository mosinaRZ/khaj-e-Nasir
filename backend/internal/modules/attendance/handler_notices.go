package attendance

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// createNotice files an absence notice for a student (self, guardian or staff).
func (h *Handler) createNotice(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		StudentID string `json:"studentId"`
		Reason    string `json:"reason"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermAttendanceView, authctx.Person(in.StudentID)); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	n, err := h.svc.CreateNotice(r.Context(), r.PathValue("id"), in.StudentID, in.Reason, uid)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusCreated, n)
	return nil
}

// deleteNotice withdraws an absence notice.
func (h *Handler) deleteNotice(w http.ResponseWriter, r *http.Request) error {
	if err := httpx.Require(r.Context(), h.authz, domain.PermAttendanceView, authctx.Person(r.PathValue("studentId"))); err != nil {
		return err
	}
	if err := h.svc.DeleteNotice(r.Context(), r.PathValue("id"), r.PathValue("studentId")); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// listNotices lists the absence notices of a session.
func (h *Handler) listNotices(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListNotices(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}
