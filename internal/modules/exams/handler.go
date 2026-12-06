package exams

import (
	"net/http"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes exam endpoints.
type Handler struct {
	svc   *Service
	authz authctx.Authorizer
	audit *audit.Service
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer, a *audit.Service) *Handler {
	return &Handler{svc: svc, authz: authz, audit: a}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	course := httpx.CourseFromPath("id")
	exam := h.svc.Target("id")
	return []httpx.Route{
		{Method: "POST", Path: "/v1/courses/{id}/exams", Summary: "Schedule an in-person exam with reminders", Tag: "exams", Perm: domain.PermExamsManage, Target: course, Handler: h.create},
		{Method: "POST", Path: "/v1/courses/{id}/exams/estimate", Summary: "Preview the SMS count of reminder rules", Tag: "exams", Perm: domain.PermExamsManage, Target: course, Handler: h.estimate},
		{Method: "GET", Path: "/v1/courses/{id}/exams", Summary: "List a course's exams", Tag: "exams", Perm: domain.PermExamsView, Target: course, Handler: h.list},
		{Method: "GET", Path: "/v1/exams/{id}", Summary: "Get an exam", Tag: "exams", Perm: domain.PermExamsView, Target: exam, Handler: h.get},
		{Method: "PATCH", Path: "/v1/exams/{id}", Summary: "Edit or reschedule an exam", Tag: "exams", Perm: domain.PermExamsManage, Target: exam, Handler: h.update},
		{Method: "POST", Path: "/v1/exams/{id}/cancel", Summary: "Cancel an exam", Tag: "exams", Perm: domain.PermExamsManage, Target: exam, Handler: h.cancel},
		{Method: "POST", Path: "/v1/exams/{id}/done", Summary: "Mark an exam as done", Tag: "exams", Perm: domain.PermExamsManage, Target: exam, Handler: h.done},
	}
}

// create schedules an exam; force (room conflict override) needs a separate permission.
func (h *Handler) create(w http.ResponseWriter, r *http.Request) error {
	var in ExamInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if in.Force {
		if err := httpx.Require(r.Context(), h.authz, domain.PermCoursesConflictForce, authctx.Org()); err != nil {
			return err
		}
	}
	uid, _ := httpx.UserID(r)
	res, err := h.svc.Create(r.Context(), r.PathValue("id"), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "exam.create", "exam", res.Exam.ID, nil, res.Exam)
	httpx.JSON(w, http.StatusCreated, res)
	return nil
}

// estimate previews the SMS count for a rule set.
func (h *Handler) estimate(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Reminders []domain.ReminderRule `json:"reminders"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	n, err := h.svc.Estimate(r.Context(), r.PathValue("id"), in.Reminders)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]int{"estimatedSms": n})
	return nil
}

// list returns a course's exams (?upcoming=true for future ones only).
func (h *Handler) list(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListByCourse(r.Context(), r.PathValue("id"), r.URL.Query().Get("upcoming") == "true")
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// get returns one exam.
func (h *Handler) get(w http.ResponseWriter, r *http.Request) error {
	e, err := h.svc.Get(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, e)
	return nil
}

// update edits an exam (a time change reschedules reminders and notifies).
func (h *Handler) update(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Title           *string                `json:"title"`
		StartsAt        *time.Time             `json:"startsAt"`
		DurationMinutes *int                   `json:"durationMinutes"`
		RoomID          *string                `json:"roomId"`
		Topics          *string                `json:"topics"`
		Notes           *string                `json:"notes"`
		Reminders       *[]domain.ReminderRule `json:"reminders"`
		Force           bool                   `json:"force"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if in.Force {
		if err := httpx.Require(r.Context(), h.authz, domain.PermCoursesConflictForce, authctx.Org()); err != nil {
			return err
		}
	}
	id := r.PathValue("id")
	before, _ := h.svc.Get(r.Context(), id)
	res, err := h.svc.Update(r.Context(), id, UpdateInput{Title: in.Title, StartsAt: in.StartsAt, DurationMinutes: in.DurationMinutes,
		RoomID: in.RoomID, Topics: in.Topics, Notes: in.Notes, Reminders: in.Reminders, Force: in.Force})
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "exam.update", "exam", id, before, res.Exam)
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// cancel cancels an exam and notifies everyone.
func (h *Handler) cancel(w http.ResponseWriter, r *http.Request) error {
	e, err := h.svc.Cancel(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "exam.cancel", "exam", e.ID, nil, e)
	httpx.JSON(w, http.StatusOK, e)
	return nil
}

// done marks an exam as finished.
func (h *Handler) done(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.MarkDone(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}
