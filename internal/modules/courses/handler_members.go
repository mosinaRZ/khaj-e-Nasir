package courses

import (
	"net/http"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// members lists the active members of a course with their names.
func (h *Handler) members(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.Members(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	ids := make([]string, 0, len(list))
	for _, e := range list {
		ids = append(ids, e.StudentID)
	}
	names := h.svc.names(r.Context(), ids)
	items := make([]map[string]any, 0, len(list))
	for _, e := range list {
		items = append(items, map[string]any{"studentId": e.StudentID, "name": names[e.StudentID], "enrolledAt": e.CreatedAt})
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": items})
	return nil
}

// addMembers enrolls students (409 schedule_conflict unless force=true).
func (h *Handler) addMembers(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		StudentIDs []string `json:"studentIds"`
		Force      bool     `json:"force"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if len(in.StudentIDs) == 0 {
		return apperr.Validation("studentIds is required")
	}
	uid, _ := httpx.UserID(r)
	res, err := h.svc.AddMembers(r.Context(), r.PathValue("id"), in.StudentIDs, in.Force, uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "course.members.add", "course", r.PathValue("id"), map[string]any{"added": res.Added, "forced": in.Force})
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// checkMembers previews the schedule conflicts of adding students.
func (h *Handler) checkMembers(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		StudentIDs []string `json:"studentIds"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	conflicts, err := h.svc.CheckMembers(r.Context(), r.PathValue("id"), in.StudentIDs)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"conflicts": conflicts})
	return nil
}

// removeMember withdraws a student from the course.
func (h *Handler) removeMember(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.RemoveMember(r.Context(), r.PathValue("id"), r.PathValue("studentId")); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "course.members.remove", "course", r.PathValue("id"), map[string]any{"studentId": r.PathValue("studentId")})
	httpx.NoContent(w)
	return nil
}

// createPattern creates a schedule pattern.
func (h *Handler) createPattern(w http.ResponseWriter, r *http.Request) error {
	var in PatternInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	p, err := h.svc.CreatePattern(r.Context(), r.PathValue("id"), in, uid)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusCreated, p)
	return nil
}

// listPatterns returns the course's schedule patterns.
func (h *Handler) listPatterns(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListPatterns(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// updatePattern partially updates a pattern (only if it belongs to the course).
func (h *Handler) updatePattern(w http.ResponseWriter, r *http.Request) error {
	p, err := h.svc.GetPattern(r.Context(), r.PathValue("pid"))
	if err != nil {
		return err
	}
	if p.CourseID != r.PathValue("id") {
		return apperr.NotFound("pattern")
	}
	var in struct {
		RoomID    *string `json:"roomId"`
		TeacherID *string `json:"teacherId"`
		Active    *bool   `json:"active"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	set := bson.M{}
	httpx.Put(set, "roomId", in.RoomID)
	httpx.Put(set, "teacherId", in.TeacherID)
	httpx.Put(set, "active", in.Active)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	if err := h.svc.UpdatePattern(r.Context(), p.ID, set); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// deletePattern soft-deletes a pattern of the course.
func (h *Handler) deletePattern(w http.ResponseWriter, r *http.Request) error {
	p, err := h.svc.GetPattern(r.Context(), r.PathValue("pid"))
	if err != nil {
		return err
	}
	if p.CourseID != r.PathValue("id") {
		return apperr.NotFound("pattern")
	}
	if err := h.svc.DeletePattern(r.Context(), p.ID); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}
