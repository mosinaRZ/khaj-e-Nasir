package rbac

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes RBAC endpoints.
type Handler struct {
	svc   *Service
	audit *audit.Service
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, a *audit.Service) *Handler { return &Handler{svc: svc, audit: a} }

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/rbac/permissions", Summary: "Permission catalogue", Tag: "rbac", Perm: domain.PermRolesView, Handler: h.permissions},
		{Method: "GET", Path: "/v1/rbac/roles", Summary: "List roles", Tag: "rbac", Perm: domain.PermRolesView, Handler: h.listRoles},
		{Method: "POST", Path: "/v1/rbac/roles", Summary: "Create a role", Tag: "rbac", Perm: domain.PermRolesManage, Handler: h.createRole},
		{Method: "PUT", Path: "/v1/rbac/roles/{id}", Summary: "Update a role", Tag: "rbac", Perm: domain.PermRolesManage, Handler: h.updateRole},
		{Method: "DELETE", Path: "/v1/rbac/roles/{id}", Summary: "Delete a role", Tag: "rbac", Perm: domain.PermRolesManage, Handler: h.deleteRole},
		{Method: "POST", Path: "/v1/rbac/assignments", Summary: "Assign a role to a user", Tag: "rbac", Perm: domain.PermGrantsAssign, Handler: h.assign},
		{Method: "DELETE", Path: "/v1/rbac/assignments/{id}", Summary: "Remove a role assignment", Tag: "rbac", Perm: domain.PermGrantsAssign, Handler: h.unassign},
		{Method: "POST", Path: "/v1/rbac/grants", Summary: "Grant a single permission", Tag: "rbac", Perm: domain.PermGrantsAssign, Handler: h.grant},
		{Method: "DELETE", Path: "/v1/rbac/grants/{id}", Summary: "Revoke a direct grant", Tag: "rbac", Perm: domain.PermGrantsAssign, Handler: h.revoke},
		{Method: "GET", Path: "/v1/users/{id}/access", Summary: "Roles and grants of a user", Tag: "rbac", Handler: h.access},
	}
}

// permissions returns the permission catalogue.
func (h *Handler) permissions(w http.ResponseWriter, r *http.Request) error {
	httpx.JSON(w, http.StatusOK, map[string]any{"items": Catalog()})
	return nil
}

// listRoles returns all roles.
func (h *Handler) listRoles(w http.ResponseWriter, r *http.Request) error {
	roles, err := h.svc.ListRoles(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": roles})
	return nil
}

// createRole creates a custom role.
func (h *Handler) createRole(w http.ResponseWriter, r *http.Request) error {
	var in RoleInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	role, err := h.svc.CreateRole(r.Context(), uid, in)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "role.create", "role", role.ID, nil, role)
	httpx.JSON(w, http.StatusCreated, role)
	return nil
}

// updateRole replaces a role's definition.
func (h *Handler) updateRole(w http.ResponseWriter, r *http.Request) error {
	var in RoleInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	id := r.PathValue("id")
	before, _ := h.svc.roles.Get(r.Context(), id)
	role, err := h.svc.UpdateRole(r.Context(), uid, id, in)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "role.update", "role", id, before, role)
	httpx.JSON(w, http.StatusOK, role)
	return nil
}

// deleteRole deletes an unused custom role.
func (h *Handler) deleteRole(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.DeleteRole(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	h.audit.Record(r.Context(), "role.delete", "role", r.PathValue("id"), nil, nil)
	httpx.NoContent(w)
	return nil
}
