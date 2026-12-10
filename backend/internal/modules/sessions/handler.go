package sessions

import (
	"net/http"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes session endpoints.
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
	sess := h.svc.TargetFromPath("id")
	return []httpx.Route{
		{Method: "POST", Path: "/v1/courses/{id}/sessions/generate", Summary: "Generate sessions from a schedule pattern", Tag: "sessions", Perm: domain.PermCoursesSchedule, Target: course, Handler: h.generate},
		{Method: "GET", Path: "/v1/courses/{id}/sessions", Summary: "List a course's sessions", Tag: "sessions", Perm: domain.PermCoursesView, Target: course, Handler: h.list},
		{Method: "POST", Path: "/v1/courses/{id}/sessions/makeup", Summary: "Create a makeup session", Tag: "sessions", Perm: domain.PermSessionsMakeup, Target: course, Handler: h.makeup},
		{Method: "GET", Path: "/v1/sessions/{id}", Summary: "Get a session", Tag: "sessions", Perm: domain.PermCoursesView, Target: sess, Handler: h.get},
		{Method: "PATCH", Path: "/v1/sessions/{id}", Summary: "Edit a session's time, room, mode or teacher", Tag: "sessions", Perm: domain.PermSessionsUpdate, Target: sess, Handler: h.update},
		{Method: "PUT", Path: "/v1/sessions/{id}/topic", Summary: "Set the session topic", Tag: "sessions", Perm: domain.PermCoursesTopics, Target: sess, Handler: h.topic},
		{Method: "POST", Path: "/v1/sessions/{id}/suspend", Summary: "Suspend a session", Tag: "sessions", Perm: domain.PermSessionsSuspend, Target: sess, Handler: h.suspend},
		{Method: "POST", Path: "/v1/sessions/{id}/resume", Summary: "Resume a suspended session", Tag: "sessions", Perm: domain.PermSessionsSuspend, Target: sess, Handler: h.resume},
		{Method: "POST", Path: "/v1/sessions/{id}/cancel", Summary: "Cancel a session", Tag: "sessions", Perm: domain.PermSessionsCancel, Target: sess, Handler: h.cancel},
		{Method: "POST", Path: "/v1/sessions/{id}/not-held", Summary: "Mark a session as not held", Tag: "sessions", Perm: domain.PermSessionsNotHeld, Target: sess, Handler: h.notHeld},
		{Method: "POST", Path: "/v1/sessions/{id}/start", Summary: "Mark a session in progress", Tag: "sessions", Perm: domain.PermSessionsUpdate, Target: sess, Handler: h.start},
		{Method: "POST", Path: "/v1/sessions/{id}/complete", Summary: "Mark a session as held", Tag: "sessions", Perm: domain.PermSessionsUpdate, Target: sess, Handler: h.complete},
	}
}

// generate creates sessions from a pattern; force needs the override permission.
func (h *Handler) generate(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		PatternID string `json:"patternId"`
		Force     bool   `json:"force"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if in.Force {
		if err := httpx.Require(r.Context(), h.authz, domain.PermCoursesConflictForce, authctx.Org()); err != nil {
			return err
		}
	}
	uid, _ := httpx.UserID(r)
	res, err := h.svc.Generate(r.Context(), r.PathValue("id"), in.PatternID, in.Force, uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "sessions.generate", "course", r.PathValue("id"),
		map[string]any{"patternId": in.PatternID, "created": res.Created, "forced": in.Force})
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// list returns a course's sessions (?from=&to=&status=).
func (h *Handler) list(w http.ResponseWriter, r *http.Request) error {
	f := ListFilter{Status: r.URL.Query().Get("status")}
	f.From, _ = httpx.QueryTime(r, "from")
	f.To, _ = httpx.QueryTime(r, "to")
	list, err := h.svc.ListByCourse(r.Context(), r.PathValue("id"), f)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// get returns one session.
func (h *Handler) get(w http.ResponseWriter, r *http.Request) error {
	s, err := h.svc.Get(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, s)
	return nil
}

// update edits a session; room/teacher conflicts return 409 unless forced.
func (h *Handler) update(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		StartsAt  *time.Time `json:"startsAt"`
		EndsAt    *time.Time `json:"endsAt"`
		RoomID    *string    `json:"roomId"`
		TeacherID *string    `json:"teacherId"`
		Mode      *string    `json:"mode"`
		Force     bool       `json:"force"`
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
	s, err := h.svc.Update(r.Context(), id, UpdateInput{StartsAt: in.StartsAt, EndsAt: in.EndsAt, RoomID: in.RoomID,
		TeacherID: in.TeacherID, Mode: in.Mode, Force: in.Force})
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "session.update", "session", id, before, s)
	httpx.JSON(w, http.StatusOK, s)
	return nil
}

// topic sets the session's topic.
func (h *Handler) topic(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Topic string `json:"topic"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := h.svc.SetTopic(r.Context(), r.PathValue("id"), in.Topic); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// makeup creates a makeup session for a missed one.
func (h *Handler) makeup(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		OriginalID string    `json:"originalSessionId"`
		StartsAt   time.Time `json:"startsAt"`
		EndsAt     time.Time `json:"endsAt"`
		Mode       string    `json:"mode"`
		RoomID     string    `json:"roomId"`
		TeacherID  string    `json:"teacherId"`
		Force      bool      `json:"force"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if in.Force {
		if err := httpx.Require(r.Context(), h.authz, domain.PermCoursesConflictForce, authctx.Org()); err != nil {
			return err
		}
	}
	uid, _ := httpx.UserID(r)
	m, err := h.svc.CreateMakeup(r.Context(), r.PathValue("id"), MakeupInput{OriginalID: in.OriginalID, StartsAt: in.StartsAt,
		EndsAt: in.EndsAt, Mode: in.Mode, RoomID: in.RoomID, TeacherID: in.TeacherID, Force: in.Force}, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "session.makeup", "session", m.ID, nil, m)
	httpx.JSON(w, http.StatusCreated, m)
	return nil
}
