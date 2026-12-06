package announcements

import (
	"net/http"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes announcement endpoints.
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
	return []httpx.Route{
		{Method: "POST", Path: "/v1/announcements", Summary: "Publish an announcement", Tag: "announcements", Handler: h.create},
		{Method: "GET", Path: "/v1/announcements", Summary: "Announcements visible to me", Tag: "announcements", Handler: h.list},
		{Method: "PATCH", Path: "/v1/announcements/{id}", Summary: "Update an announcement", Tag: "announcements", Handler: h.update},
		{Method: "DELETE", Path: "/v1/announcements/{id}", Summary: "Delete an announcement", Tag: "announcements", Handler: h.delete},
	}
}

// targetOf returns the permission target of an announcement scope.
func targetOf(scopeKind, courseID string) authctx.Target {
	if scopeKind == domain.ScopeCourse {
		return authctx.Course(courseID)
	}
	return authctx.Org()
}

// create publishes an announcement after a scope-aware permission check.
func (h *Handler) create(w http.ResponseWriter, r *http.Request) error {
	var in Input
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermAnnouncements, targetOf(in.ScopeKind, in.CourseID)); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	a, err := h.svc.Create(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "announcement.create", "announcement", a.ID, nil, a)
	httpx.JSON(w, http.StatusCreated, a)
	return nil
}

// list returns the announcements visible to the caller.
func (h *Handler) list(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	all := httpx.Allowed(r.Context(), h.authz, domain.PermAnnouncements, authctx.Org())
	items, err := h.svc.ListVisible(r.Context(), uid, all)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": items, "generatedAt": time.Now().UTC()})
	return nil
}

// update edits an announcement the caller may manage.
func (h *Handler) update(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Title     *string `json:"title"`
		Body      *string `json:"body"`
		Pinned    *bool   `json:"pinned"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	cur, err := h.svc.Get(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermAnnouncements, targetOf(cur.ScopeKind, cur.CourseID)); err != nil {
		return err
	}
	set := bson.M{}
	httpx.Put(set, "title", in.Title)
	httpx.Put(set, "body", in.Body)
	httpx.Put(set, "pinned", in.Pinned)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	a, err := h.svc.Update(r.Context(), cur.ID, set)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "announcement.update", "announcement", cur.ID, cur, a)
	httpx.JSON(w, http.StatusOK, a)
	return nil
}

// delete removes an announcement the caller may manage.
func (h *Handler) delete(w http.ResponseWriter, r *http.Request) error {
	cur, err := h.svc.Get(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermAnnouncements, targetOf(cur.ScopeKind, cur.CourseID)); err != nil {
		return err
	}
	if err := h.svc.Delete(r.Context(), cur.ID); err != nil {
		return err
	}
	h.audit.Record(r.Context(), "announcement.delete", "announcement", cur.ID, cur, nil)
	httpx.NoContent(w)
	return nil
}
