package live

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// banTarget returns the permission target of a ban (course or organisation).
func banTarget(courseID string) authctx.Target {
	if courseID != "" {
		return authctx.Course(courseID)
	}
	return authctx.Org()
}

// createBan bans a user; course bans need live.ban in that course, global bans at org level.
func (h *Handler) createBan(w http.ResponseWriter, r *http.Request) error {
	var in BanInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermLiveBan, banTarget(in.CourseID)); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	b, err := h.svc.CreateBan(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "ban.create", "user", in.UserID, nil, b)
	httpx.JSON(w, http.StatusCreated, b)
	return nil
}

// listBans lists bans (?userId=&courseId=&active=true).
func (h *Handler) listBans(w http.ResponseWriter, r *http.Request) error {
	q := r.URL.Query()
	list, err := h.svc.ListBans(r.Context(), q.Get("userId"), q.Get("courseId"), q.Get("active") == "true")
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// revokeBan lifts a ban after checking the permission for its scope.
func (h *Handler) revokeBan(w http.ResponseWriter, r *http.Request) error {
	b, err := h.svc.GetBan(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermLiveBan, banTarget(b.CourseID)); err != nil {
		return err
	}
	if err := h.svc.RevokeBan(r.Context(), b.ID); err != nil {
		return err
	}
	h.audit.Record(r.Context(), "ban.revoke", "user", b.UserID, b, nil)
	httpx.NoContent(w)
	return nil
}
