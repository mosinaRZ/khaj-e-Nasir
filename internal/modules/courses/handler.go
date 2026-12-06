package courses

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes course endpoints.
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
	return []httpx.Route{
		{Method: "POST", Path: "/v1/courses", Summary: "Create a course", Tag: "courses", Perm: domain.PermCoursesCreate, Handler: h.create},
		{Method: "GET", Path: "/v1/courses", Summary: "List visible courses", Tag: "courses", Handler: h.list},
		{Method: "GET", Path: "/v1/courses/{id}", Summary: "Get a course", Tag: "courses", Perm: domain.PermCoursesView, Target: course, Handler: h.get},
		{Method: "PATCH", Path: "/v1/courses/{id}", Summary: "Update a course", Tag: "courses", Perm: domain.PermCoursesUpdate, Target: course, Handler: h.update},
		{Method: "POST", Path: "/v1/courses/{id}/archive", Summary: "Archive a course", Tag: "courses", Perm: domain.PermCoursesArchive, Handler: h.archive},
		{Method: "PUT", Path: "/v1/courses/{id}/teachers", Summary: "Set course teachers", Tag: "courses", Perm: domain.PermCoursesTeachers, Handler: h.setTeachers},
		{Method: "PUT", Path: "/v1/courses/{id}/monitors", Summary: "Set class monitors", Tag: "courses", Perm: domain.PermCoursesMonitors, Target: course, Handler: h.setMonitors},
		{Method: "GET", Path: "/v1/courses/{id}/members", Summary: "List course members", Tag: "courses", Perm: domain.PermUsersView, Target: course, Handler: h.members},
		{Method: "POST", Path: "/v1/courses/{id}/members", Summary: "Add students to a course", Tag: "courses", Perm: domain.PermCoursesMembers, Target: course, Handler: h.addMembers},
		{Method: "POST", Path: "/v1/courses/{id}/members/check", Summary: "Preview student schedule conflicts", Tag: "courses", Perm: domain.PermCoursesMembers, Target: course, Handler: h.checkMembers},
		{Method: "DELETE", Path: "/v1/courses/{id}/members/{studentId}", Summary: "Remove a student from a course", Tag: "courses", Perm: domain.PermCoursesMembers, Target: course, Handler: h.removeMember},
		{Method: "POST", Path: "/v1/courses/{id}/patterns", Summary: "Create a schedule pattern", Tag: "courses", Perm: domain.PermCoursesSchedule, Target: course, Handler: h.createPattern},
		{Method: "GET", Path: "/v1/courses/{id}/patterns", Summary: "List schedule patterns", Tag: "courses", Perm: domain.PermCoursesView, Target: course, Handler: h.listPatterns},
		{Method: "PATCH", Path: "/v1/courses/{id}/patterns/{pid}", Summary: "Update a schedule pattern", Tag: "courses", Perm: domain.PermCoursesSchedule, Target: course, Handler: h.updatePattern},
		{Method: "DELETE", Path: "/v1/courses/{id}/patterns/{pid}", Summary: "Delete a schedule pattern", Tag: "courses", Perm: domain.PermCoursesSchedule, Target: course, Handler: h.deletePattern},
	}
}

// create creates a course.
func (h *Handler) create(w http.ResponseWriter, r *http.Request) error {
	var in CourseInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	c, err := h.svc.Create(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "course.create", "course", c.ID, nil, c)
	httpx.JSON(w, http.StatusCreated, c)
	return nil
}

// list returns the courses visible to the caller.
func (h *Handler) list(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	f := ListFilter{Status: r.URL.Query().Get("status"), TermID: r.URL.Query().Get("termId"), Query: r.URL.Query().Get("q")}
	f.All = httpx.Allowed(r.Context(), h.authz, domain.PermCoursesView, authctx.Org())
	if !f.All {
		if f.VisibleIDs, err = h.svc.VisibleCourseIDs(r.Context(), uid); err != nil {
			return err
		}
	}
	page, limit := httpx.PageParams(r)
	res, err := h.svc.List(r.Context(), f, page, limit)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// get returns a course with teacher and monitor names.
func (h *Handler) get(w http.ResponseWriter, r *http.Request) error {
	c, err := h.svc.Get(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	names := h.svc.names(r.Context(), append(append([]string{}, c.TeacherIDs...), c.MonitorIDs...))
	httpx.JSON(w, http.StatusOK, map[string]any{"course": c, "names": names})
	return nil
}

// update partially updates a course.
func (h *Handler) update(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Name          *string   `json:"name"`
		Titles        *[]string `json:"titles"`
		TermID        *string   `json:"termId"`
		Description   *string   `json:"description"`
		Routine       *string   `json:"routine"`
		DefaultRoomID *string   `json:"defaultRoomId"`
		Capacity      *int      `json:"capacity"`
		DefaultFee    *int64    `json:"defaultFee"`
		Status        *string   `json:"status"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	set := map[string]any{}
	httpx.Put(set, "name", in.Name)
	httpx.Put(set, "titles", in.Titles)
	httpx.Put(set, "termId", in.TermID)
	httpx.Put(set, "description", in.Description)
	httpx.Put(set, "routine", in.Routine)
	httpx.Put(set, "defaultRoomId", in.DefaultRoomID)
	httpx.Put(set, "capacity", in.Capacity)
	httpx.Put(set, "defaultFee", in.DefaultFee)
	httpx.Put(set, "status", in.Status)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	c, err := h.svc.Update(r.Context(), r.PathValue("id"), set)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "course.update", "course", c.ID, set)
	httpx.JSON(w, http.StatusOK, c)
	return nil
}

// archive archives a course.
func (h *Handler) archive(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.Archive(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	h.audit.Record(r.Context(), "course.archive", "course", r.PathValue("id"), nil, nil)
	httpx.NoContent(w)
	return nil
}

// setTeachers replaces the course's teachers.
func (h *Handler) setTeachers(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		TeacherIDs []string `json:"teacherIds"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	c, err := h.svc.SetTeachers(r.Context(), r.PathValue("id"), in.TeacherIDs, uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "course.teachers", "course", c.ID, map[string]any{"teacherIds": c.TeacherIDs})
	httpx.JSON(w, http.StatusOK, c)
	return nil
}

// setMonitors replaces the course's monitors.
func (h *Handler) setMonitors(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		MonitorIDs []string `json:"monitorIds"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	c, err := h.svc.SetMonitors(r.Context(), r.PathValue("id"), in.MonitorIDs, uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "course.monitors", "course", c.ID, map[string]any{"monitorIds": c.MonitorIDs})
	httpx.JSON(w, http.StatusOK, c)
	return nil
}
