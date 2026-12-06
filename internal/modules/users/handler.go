package users

import (
	"context"
	"net/http"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/storage"
)

// Handler exposes user endpoints.
type Handler struct {
	svc   *Service
	authz authctx.Authorizer
	hier  authctx.Hierarchy
	audit *audit.Service
	files *storage.Local
}

// NewHandler creates the HTTP handler. hier decides which users the caller may
// administer (it must not be nil; every mutation of another account goes
// through it).
func NewHandler(svc *Service, authz authctx.Authorizer, hier authctx.Hierarchy, a *audit.Service, files *storage.Local) *Handler {
	return &Handler{svc: svc, authz: authz, hier: hier, audit: a, files: files}
}

// requireManage returns a Forbidden error unless the caller may administer the
// target account. It fails closed when no hierarchy is configured.
func (h *Handler) requireManage(r *http.Request, targetID string) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	if h.hier == nil {
		return apperr.Forbidden("account hierarchy is not configured")
	}
	return h.hier.CanManageUser(r.Context(), uid, targetID)
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/me", Summary: "Current user with linked children", Tag: "users", Handler: h.me},
		{Method: "POST", Path: "/v1/users", Summary: "Create a user", Tag: "users", Perm: domain.PermUsersCreate, Handler: h.create},
		{Method: "GET", Path: "/v1/users", Summary: "List and filter users", Tag: "users", Perm: domain.PermUsersView, Handler: h.list},
		{Method: "GET", Path: "/v1/users/{id}", Summary: "Get a user", Tag: "users", Handler: h.get},
		{Method: "PATCH", Path: "/v1/users/{id}", Summary: "Update a user", Tag: "users", Perm: domain.PermUsersUpdate, Handler: h.update},
		{Method: "POST", Path: "/v1/users/{id}/deactivate", Summary: "Deactivate a user", Tag: "users", Perm: domain.PermUsersDeactivate, Handler: h.deactivate},
		{Method: "POST", Path: "/v1/users/{id}/activate", Summary: "Re-activate a user", Tag: "users", Perm: domain.PermUsersDeactivate, Handler: h.activate},
		{Method: "GET", Path: "/v1/users/{id}/children", Summary: "List a guardian's children", Tag: "users", Handler: h.children},
		{Method: "POST", Path: "/v1/users/{id}/children", Summary: "Link a child to a guardian", Tag: "users", Perm: domain.PermUsersRelations, Handler: h.addChild},
		{Method: "DELETE", Path: "/v1/users/{id}/children/{studentId}", Summary: "Unlink a child", Tag: "users", Perm: domain.PermUsersRelations, Handler: h.removeChild},
		{Method: "POST", Path: "/v1/users/{id}/photo", Summary: "Upload a profile photo", Tag: "users", Perm: domain.PermUsersUpdate, Handler: h.uploadPhoto},
		{Method: "GET", Path: "/v1/users/{id}/photo", Summary: "Download a profile photo", Tag: "users", Handler: h.photo},
	}
}

// isSelfOrGuardian reports whether the caller is the user or the user's guardian.
func (h *Handler) isSelfOrGuardian(ctx context.Context, uid, target string) bool {
	return uid == target || h.svc.IsGuardianOf(ctx, uid, target)
}

// canView reports whether the caller may view the target user's profile.
func (h *Handler) canView(ctx context.Context, uid, target string) bool {
	return h.isSelfOrGuardian(ctx, uid, target) || httpx.Allowed(ctx, h.authz, domain.PermUsersView, authctx.Person(target))
}

// canSeeSensitive reports whether the caller may see national ID and birth date.
func (h *Handler) canSeeSensitive(ctx context.Context, uid, target string) bool {
	return h.isSelfOrGuardian(ctx, uid, target) || httpx.Allowed(ctx, h.authz, domain.PermUsersViewSensitive, authctx.Org())
}

// me returns the current user and the profiles of linked children.
func (h *Handler) me(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	u, err := h.svc.Get(r.Context(), uid)
	if err != nil {
		return err
	}
	kidIDs, err := h.svc.ChildrenOf(r.Context(), uid)
	if err != nil {
		return err
	}
	kids, err := h.svc.GetMany(r.Context(), kidIDs)
	if err != nil {
		return err
	}
	views := make([]View, 0, len(kids))
	for _, k := range kids {
		views = append(views, ToView(k, true))
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"user": ToView(*u, true), "children": views})
	return nil
}

// create creates a user.
func (h *Handler) create(w http.ResponseWriter, r *http.Request) error {
	var in CreateInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	u, err := h.svc.Create(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "user.create", "user", u.ID, nil, ToAuditView(*u))
	httpx.JSON(w, http.StatusCreated, ToView(*u, true))
	return nil
}

// list returns a filtered page of users.
func (h *Handler) list(w http.ResponseWriter, r *http.Request) error {
	q := r.URL.Query()
	page, limit := httpx.PageParams(r)
	res, err := h.svc.List(r.Context(), ListFilter{Query: q.Get("q"), Kind: q.Get("kind"), Status: q.Get("status"), CourseID: q.Get("courseId")}, page, limit)
	if err != nil {
		return err
	}
	sensitive := httpx.Allowed(r.Context(), h.authz, domain.PermUsersViewSensitive, authctx.Org())
	items := make([]View, 0, len(res.Items))
	for _, u := range res.Items {
		items = append(items, ToView(u, sensitive))
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": items, "total": res.Total, "page": res.Page, "limit": res.Limit})
	return nil
}

// get returns one user's profile if the caller may view it.
func (h *Handler) get(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	id := r.PathValue("id")
	if !h.canView(r.Context(), uid, id) {
		return apperr.Forbidden("you may not view this user")
	}
	u, err := h.svc.Get(r.Context(), id)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, ToView(*u, h.canSeeSensitive(r.Context(), uid, id)))
	return nil
}

// update partially updates a user.
func (h *Handler) update(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		FirstName  *string `json:"firstName"`
		LastName   *string `json:"lastName"`
		NationalID *string `json:"nationalId"`
		Phone      *string `json:"phone"`
		BirthDate  *string `json:"birthDate"`
		Title      *string `json:"title"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	set := map[string]any{}
	httpx.Put(set, "firstName", in.FirstName)
	httpx.Put(set, "lastName", in.LastName)
	httpx.Put(set, "nationalId", in.NationalID)
	httpx.Put(set, "phone", in.Phone)
	httpx.Put(set, "title", in.Title)
	if in.BirthDate != nil {
		bd, err := timex.ParseDate(*in.BirthDate)
		if err != nil {
			return apperr.Validation("birthDate must be YYYY-MM-DD")
		}
		set["birthDate"] = bd
	}
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	id := r.PathValue("id")
	if err := h.requireManage(r, id); err != nil {
		return err
	}
	before, err := h.svc.Get(r.Context(), id)
	if err != nil {
		return err
	}
	after, err := h.svc.Update(r.Context(), id, set)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "user.update", "user", id, ToAuditView(*before), ToAuditView(*after))
	httpx.JSON(w, http.StatusOK, ToView(*after, true))
	return nil
}

// deactivate disables an account (history is preserved).
func (h *Handler) deactivate(w http.ResponseWriter, r *http.Request) error {
	return h.setStatus(w, r, domain.UserInactive, "user.deactivate")
}

// activate re-enables an account.
func (h *Handler) activate(w http.ResponseWriter, r *http.Request) error {
	return h.setStatus(w, r, domain.UserActive, "user.activate")
}

// setStatus changes the account status and audits the change.
func (h *Handler) setStatus(w http.ResponseWriter, r *http.Request, st domain.UserStatus, action string) error {
	id := r.PathValue("id")
	if err := h.requireManage(r, id); err != nil {
		return err
	}
	if uid, _ := httpx.UserID(r); st == domain.UserInactive && uid == id {
		return apperr.Conflict("you cannot deactivate your own account")
	}
	if err := h.svc.SetStatus(r.Context(), id, st); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), action, "user", id, map[string]any{"at": time.Now().UTC()})
	httpx.NoContent(w)
	return nil
}
