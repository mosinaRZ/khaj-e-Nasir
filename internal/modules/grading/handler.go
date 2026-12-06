package grading

import (
	"context"
	"net/http"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/storage"
)

// Subjects returns the person IDs a user acts for (implemented by users).
type Subjects interface {
	Subjects(ctx context.Context, userID string) ([]string, error)
}

// Handler exposes assignment and grade endpoints.
type Handler struct {
	svc      *Service
	authz    authctx.Authorizer
	audit    *audit.Service
	files    *storage.Local
	subjects Subjects
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer, a *audit.Service, files *storage.Local, sub Subjects) *Handler {
	return &Handler{svc: svc, authz: authz, audit: a, files: files, subjects: sub}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	course := httpx.CourseFromPath("id")
	asg := h.svc.AssignmentTarget("id")
	return []httpx.Route{
		{Method: "POST", Path: "/v1/courses/{id}/assignments", Summary: "Create an assignment", Tag: "grading", Perm: domain.PermAssignmentsManage, Target: course, Handler: h.createAssignment},
		{Method: "GET", Path: "/v1/courses/{id}/assignments", Summary: "List a course's assignments", Tag: "grading", Perm: domain.PermAssignmentsView, Target: course, Handler: h.listAssignments},
		{Method: "GET", Path: "/v1/assignments/{id}", Summary: "Get an assignment", Tag: "grading", Perm: domain.PermAssignmentsView, Target: asg, Handler: h.getAssignment},
		{Method: "PATCH", Path: "/v1/assignments/{id}", Summary: "Update or archive an assignment", Tag: "grading", Perm: domain.PermAssignmentsManage, Target: asg, Handler: h.updateAssignment},
		{Method: "POST", Path: "/v1/assignments/{id}/attachments", Summary: "Upload an assignment attachment", Tag: "grading", Perm: domain.PermAssignmentsManage, Target: asg, Handler: h.uploadAttachment},
		{Method: "GET", Path: "/v1/assignments/{id}/attachments/{index}", Summary: "Download an attachment", Tag: "grading", Perm: domain.PermAssignmentsView, Target: asg, Handler: h.downloadAttachment},
		{Method: "PUT", Path: "/v1/courses/{id}/grades", Summary: "Record grades for students", Tag: "grading", Perm: domain.PermGradesRecord, Target: course, Handler: h.recordGrades},
		{Method: "GET", Path: "/v1/courses/{id}/grades", Summary: "List grades of a course", Tag: "grading", Perm: domain.PermGradesView, Target: course, Handler: h.courseGrades},
		{Method: "PATCH", Path: "/v1/grades/{id}", Summary: "Edit a recorded grade", Tag: "grading", Perm: domain.PermGradesEdit, Target: h.svc.GradeTarget("id"), Handler: h.updateGrade},
		{Method: "GET", Path: "/v1/students/{id}/grades", Summary: "A student's grades and average", Tag: "grading", Perm: domain.PermGradesView, Target: httpx.PersonFromPath("id"), Handler: h.studentGrades},
	}
}

// createAssignment creates an assignment in the course.
func (h *Handler) createAssignment(w http.ResponseWriter, r *http.Request) error {
	var in AssignmentInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	a, err := h.svc.CreateAssignment(r.Context(), r.PathValue("id"), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "assignment.create", "assignment", a.ID, nil, a)
	httpx.JSON(w, http.StatusCreated, a)
	return nil
}

// listAssignments lists the published assignments (?archived=true includes archived).
func (h *Handler) listAssignments(w http.ResponseWriter, r *http.Request) error {
	arch := r.URL.Query().Get("archived") == "true" &&
		httpx.Allowed(r.Context(), h.authz, domain.PermAssignmentsManage, authctx.Course(r.PathValue("id")))
	list, err := h.svc.ListAssignments(r.Context(), r.PathValue("id"), arch)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// getAssignment returns one assignment.
func (h *Handler) getAssignment(w http.ResponseWriter, r *http.Request) error {
	a, err := h.svc.GetAssignment(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, a)
	return nil
}

// updateAssignment partially updates an assignment (status archived hides it).
func (h *Handler) updateAssignment(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Title       *string `json:"title"`
		Description *string `json:"description"`
		Status      *string `json:"status"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	set := bson.M{}
	httpx.Put(set, "title", in.Title)
	httpx.Put(set, "description", in.Description)
	httpx.Put(set, "status", in.Status)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	a, err := h.svc.UpdateAssignment(r.Context(), r.PathValue("id"), set)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "assignment.update", "assignment", a.ID, set)
	httpx.JSON(w, http.StatusOK, a)
	return nil
}
