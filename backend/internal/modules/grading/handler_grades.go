package grading

import (
	"net/http"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// recordGrades stores grades; every created/updated entry is audited.
func (h *Handler) recordGrades(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Entries []GradeInput `json:"entries"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if len(in.Entries) == 0 || len(in.Entries) > 300 {
		return apperr.Validation("entries must contain between 1 and 300 items")
	}
	uid, _ := httpx.UserID(r)
	created, updated, err := h.svc.RecordGrades(r.Context(), r.PathValue("id"), in.Entries, uid)
	if err != nil {
		return err
	}
	for _, g := range created {
		h.audit.Record(r.Context(), "grade.create", "grade", g.ID, nil, g)
	}
	for _, g := range updated {
		h.audit.Record(r.Context(), "grade.upsert", "grade", g.ID, nil, g)
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"created": len(created), "updated": len(updated)})
	return nil
}

// updateGrade edits a grade; the previous value is kept in the audit log.
func (h *Handler) updateGrade(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Score     *float64 `json:"score"`
		MaxScore  *float64 `json:"maxScore"`
		Title     *string  `json:"title"`
		Note      *string  `json:"note"`
		Delivered *bool    `json:"delivered"`
		Reason    string   `json:"reason"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if in.Reason == "" {
		return apperr.Validation("reason is required when editing a recorded grade")
	}
	set := bson.M{}
	httpx.Put(set, "score", in.Score)
	httpx.Put(set, "maxScore", in.MaxScore)
	httpx.Put(set, "title", in.Title)
	httpx.Put(set, "note", in.Note)
	httpx.Put(set, "delivered", in.Delivered)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	id := r.PathValue("id")
	before, err := h.svc.GetGrade(r.Context(), id)
	if err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	after, err := h.svc.UpdateGrade(r.Context(), id, set, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "grade.edit", "grade", id, before, after)
	h.audit.RecordMeta(r.Context(), "grade.edit.reason", "grade", id, map[string]any{"reason": in.Reason})
	httpx.JSON(w, http.StatusOK, after)
	return nil
}

// courseGrades lists a course's grades. Staff see everyone's grades; other
// members (students, guardians) only see their own and their children's.
func (h *Handler) courseGrades(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	courseID := r.PathValue("id")
	var only []string
	if !httpx.Allowed(r.Context(), h.authz, domain.PermGradesRecord, authctx.Course(courseID)) {
		if only, err = h.subjects.Subjects(r.Context(), uid); err != nil {
			return err
		}
	}
	list, err := h.svc.ListCourseGrades(r.Context(), courseID, only)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list, "average": Average(list)})
	return nil
}

// studentGrades returns a student's grades with the average (?courseId=).
func (h *Handler) studentGrades(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListStudentGrades(r.Context(), r.PathValue("id"), r.URL.Query().Get("courseId"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list, "average": Average(list)})
	return nil
}
