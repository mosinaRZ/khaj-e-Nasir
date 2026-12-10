package rbac

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// assign gives a role to a user within a scope.
func (h *Handler) assign(w http.ResponseWriter, r *http.Request) error {
	var in AssignInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	a, err := h.svc.AssignRole(r.Context(), uid, in)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "rbac.assign", "user", in.UserID, nil, a)
	httpx.JSON(w, http.StatusCreated, a)
	return nil
}

// unassign removes a role assignment.
func (h *Handler) unassign(w http.ResponseWriter, r *http.Request) error {
	uid, _ := httpx.UserID(r)
	a, err := h.svc.RemoveAssignmentByID(r.Context(), uid, r.PathValue("id"))
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "rbac.unassign", "user", a.UserID, a, nil)
	httpx.NoContent(w)
	return nil
}

// grant gives a user a single permission within a scope.
func (h *Handler) grant(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		UserID     string `json:"userId"`
		Permission string `json:"permission"`
		ScopeKind  string `json:"scopeKind"`
		ScopeID    string `json:"scopeId"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	g, err := h.svc.AddGrant(r.Context(), uid, domain.DirectGrant{UserID: in.UserID, Permission: in.Permission, ScopeKind: in.ScopeKind, ScopeID: in.ScopeID})
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "rbac.grant", "user", in.UserID, nil, g)
	httpx.JSON(w, http.StatusCreated, g)
	return nil
}

// revoke removes a direct grant.
func (h *Handler) revoke(w http.ResponseWriter, r *http.Request) error {
	uid, _ := httpx.UserID(r)
	g, err := h.svc.RemoveGrant(r.Context(), uid, r.PathValue("id"))
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "rbac.revoke", "user", g.UserID, g, nil)
	httpx.NoContent(w)
	return nil
}

// access returns the roles and grants of a user (self or roles.view holders).
func (h *Handler) access(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	id := r.PathValue("id")
	if uid != id {
		ok, err := h.svc.Can(r.Context(), uid, domain.PermRolesView, orgTarget())
		if err != nil {
			return err
		}
		if !ok {
			return apperr.Forbidden("missing permission " + domain.PermRolesView)
		}
	}
	v, err := h.svc.Access(r.Context(), id)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, v)
	return nil
}
