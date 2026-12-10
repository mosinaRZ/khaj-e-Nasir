package users

import (
	"net/http"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// children lists the children of a guardian (self, or users with view rights).
func (h *Handler) children(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	id := r.PathValue("id")
	if !h.canView(r.Context(), uid, id) {
		return apperr.Forbidden("you may not view this user")
	}
	ids, err := h.svc.ChildrenOf(r.Context(), id)
	if err != nil {
		return err
	}
	kids, err := h.svc.GetMany(r.Context(), ids)
	if err != nil {
		return err
	}
	views := make([]View, 0, len(kids))
	for _, k := range kids {
		views = append(views, ToView(k, h.canSeeSensitive(r.Context(), uid, k.ID)))
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": views})
	return nil
}

// addChild links a student to the guardian in the path.
func (h *Handler) addChild(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		StudentID string `json:"studentId"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	if err := h.svc.AddChild(r.Context(), r.PathValue("id"), in.StudentID, uid); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "relation.add", "user", r.PathValue("id"), map[string]any{"studentId": in.StudentID})
	httpx.NoContent(w)
	return nil
}

// removeChild unlinks a student from the guardian in the path.
func (h *Handler) removeChild(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.RemoveChild(r.Context(), r.PathValue("id"), r.PathValue("studentId")); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "relation.remove", "user", r.PathValue("id"), map[string]any{"studentId": r.PathValue("studentId")})
	httpx.NoContent(w)
	return nil
}
