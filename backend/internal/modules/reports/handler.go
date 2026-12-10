package reports

import (
	"net/http"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/scoring"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes report endpoints.
type Handler struct {
	svc   *Service
	authz authctx.Authorizer
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer) *Handler {
	return &Handler{svc: svc, authz: authz}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/students/{id}/report", Summary: "Detailed academic report of a student", Tag: "reports", Perm: domain.PermReportsView, Target: httpx.PersonFromPath("id"), Handler: h.student},
		{Method: "GET", Path: "/v1/courses/{id}/report", Summary: "Course statistics (staff)", Tag: "reports", Handler: h.course},
		{Method: "GET", Path: "/v1/reports/institute", Summary: "Institute dashboard", Tag: "reports", Perm: domain.PermReportsView, Handler: h.institute},
		{Method: "GET", Path: "/v1/reports/teacher", Summary: "My teaching dashboard", Tag: "reports", Handler: h.teacher},
		{Method: "GET", Path: "/v1/reports/export/course", Summary: "Course report as CSV", Tag: "reports", Handler: h.exportCourse},
		{Method: "GET", Path: "/v1/reports/export/leaderboard", Summary: "Leaderboard as CSV", Tag: "reports", Perm: domain.PermReportsExport, Handler: h.exportLeaderboard},
		{Method: "GET", Path: "/v1/reports/export/payments", Summary: "Payments as CSV", Tag: "reports", Perm: domain.PermReportsExport, Handler: h.exportPayments},
	}
}

// requireCourseStaff allows only staff of the course (not students/guardians).
func (h *Handler) requireCourseStaff(r *http.Request, courseID string) error {
	t := authctx.Course(courseID)
	if err := httpx.Require(r.Context(), h.authz, domain.PermReportsView, t); err != nil {
		return err
	}
	return httpx.RequireAny(r.Context(), h.authz, []string{domain.PermAttendanceRecord, domain.PermGradesRecord, domain.PermScoresGive}, t)
}

// student returns a student's report; finance is included only for those who may see it.
func (h *Handler) student(w http.ResponseWriter, r *http.Request) error {
	id := r.PathValue("id")
	rep, err := h.svc.StudentReportFor(r.Context(), id)
	if err != nil {
		return err
	}
	if httpx.Allowed(r.Context(), h.authz, domain.PermFinanceViewPay, authctx.Person(id)) {
		if rep.Finance, err = h.svc.d.Finance.SummaryFor(r.Context(), id); err != nil {
			return err
		}
	}
	httpx.JSON(w, http.StatusOK, rep)
	return nil
}

// course returns the statistics of a course (staff only).
func (h *Handler) course(w http.ResponseWriter, r *http.Request) error {
	if err := h.requireCourseStaff(r, r.PathValue("id")); err != nil {
		return err
	}
	rep, err := h.svc.CourseReportFor(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, rep)
	return nil
}

// institute returns the institute-wide dashboard.
func (h *Handler) institute(w http.ResponseWriter, r *http.Request) error {
	d, err := h.svc.InstituteDashboard(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, d)
	return nil
}

// teacher returns the caller's own teaching dashboard.
func (h *Handler) teacher(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	d, err := h.svc.TeacherDashboardFor(r.Context(), uid)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, d)
	return nil
}

// csvHeaders prepares a CSV download response.
func csvHeaders(w http.ResponseWriter, name string) {
	w.Header().Set("Content-Type", "text/csv; charset=utf-8")
	w.Header().Set("Content-Disposition", `attachment; filename="`+name+`"`)
}

// exportCourse streams the course report as CSV (course staff with export rights).
func (h *Handler) exportCourse(w http.ResponseWriter, r *http.Request) error {
	courseID := r.URL.Query().Get("courseId")
	if err := h.requireCourseStaff(r, courseID); err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermReportsExport, authctx.Course(courseID)); err != nil {
		return err
	}
	csvHeaders(w, "course-report.csv")
	return h.svc.WriteCourseCSV(r.Context(), w, courseID)
}

// exportLeaderboard streams the leaderboard as CSV (?range=all|term).
func (h *Handler) exportLeaderboard(w http.ResponseWriter, r *http.Request) error {
	rng := scoring.RangeAll
	if r.URL.Query().Get("range") == scoring.RangeTerm {
		rng = scoring.RangeTerm
	}
	csvHeaders(w, "leaderboard.csv")
	return h.svc.WriteLeaderboardCSV(r.Context(), w, rng)
}

// exportPayments streams payments as CSV (needs finance view rights too).
func (h *Handler) exportPayments(w http.ResponseWriter, r *http.Request) error {
	if err := httpx.Require(r.Context(), h.authz, domain.PermFinanceViewPay, authctx.Org()); err != nil {
		return err
	}
	from, _ := httpx.QueryTime(r, "from")
	to, ok := httpx.QueryTime(r, "to")
	if !ok {
		to = time.Now().UTC().AddDate(0, 0, 1)
	}
	csvHeaders(w, "payments.csv")
	return h.svc.WritePaymentsCSV(r.Context(), w, from, to)
}
