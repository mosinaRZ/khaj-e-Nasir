package overview

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes the overview endpoints.
type Handler struct{ svc *Service }

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service) *Handler { return &Handler{svc: svc} }

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/me/courses", Summary: "My classes with progress (student, guardian or teacher)", Tag: "overview", Handler: h.myCourses},
		{Method: "GET", Path: "/v1/courses/{id}/overview", Summary: "A class with all sessions and my attendance", Tag: "overview", Perm: domain.PermCoursesView, Target: httpx.CourseFromPath("id"), Handler: h.course},
	}
}

// myCourses returns the caller's course cards (?student=<childId> for guardians).
func (h *Handler) myCourses(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	cards, err := h.svc.MyCourses(r.Context(), uid, r.URL.Query().Get("student"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": cards})
	return nil
}

// course returns one course card with every session (and the student's attendance).
func (h *Handler) course(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	student := r.URL.Query().Get("student")
	if student != "" {
		subjects, err := h.svc.src.Users.Subjects(r.Context(), uid)
		if err != nil || !contains(subjects, student) {
			return apperr.Forbidden("you may only view your own or your children's attendance")
		}
	}
	card, list, err := h.svc.Card(r.Context(), r.PathValue("id"), student, "viewer")
	if err != nil {
		return err
	}
	att := map[string]string{}
	if student != "" {
		if _, recs, err := h.svc.src.Attendance.StudentStats(r.Context(), student, r.PathValue("id")); err == nil {
			for _, rec := range recs {
				att[rec.SessionID] = rec.Status
			}
		}
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"card": card, "sessions": SessionList(list, att)})
	return nil
}
