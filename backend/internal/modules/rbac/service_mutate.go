package rbac

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/mongox"
)

// AssignInput describes a role assignment request.
type AssignInput struct {
	UserID    string `json:"userId"`
	RoleID    string `json:"roleId"`
	ScopeKind string `json:"scopeKind"`
	ScopeID   string `json:"scopeId"`
}

// validScope checks a scope kind/id combination.
func validScope(kind, id string) error {
	switch kind {
	case domain.ScopeOrg, domain.ScopeSelf:
		if id != "" {
			return apperr.Validation("scopeId must be empty for org and self scopes")
		}
	case domain.ScopeCourse:
		if id == "" {
			return apperr.Validation("scopeId (course ID) is required for course scope")
		}
	default:
		return apperr.Validation("scopeKind must be org, course or self")
	}
	return nil
}

// checkGrantable enforces the anti-escalation rule: the granting user must
// hold every permission they hand out, for the same target.
func (s *Service) checkGrantable(ctx context.Context, by string, perms []string, kind, scopeID string) error {
	target := authctx.Org()
	if kind == domain.ScopeCourse {
		target = authctx.Course(scopeID)
	}
	head := s.IsHead(ctx, by)
	for _, p := range perms {
		if p == "*" {
			if !head {
				return apperr.Forbidden("only the head can grant the wildcard permission")
			}
			continue
		}
		if _, ok := s.catalog[p]; !ok {
			return apperr.Validation("unknown permission " + p)
		}
		ok, err := s.Can(ctx, by, p, target)
		if err != nil {
			return err
		}
		if !ok {
			return apperr.Forbidden("you cannot grant permission " + p + " because you do not hold it")
		}
	}
	return nil
}

// AssignRole gives a user a role within a scope after authorization checks.
func (s *Service) AssignRole(ctx context.Context, by string, in AssignInput) (*domain.RoleAssignment, error) {
	if err := validScope(in.ScopeKind, in.ScopeID); err != nil {
		return nil, err
	}
	role, err := s.roles.Get(ctx, in.RoleID)
	if err != nil {
		return nil, err
	}
	if err := s.checkGrantable(ctx, by, role.Permissions, in.ScopeKind, in.ScopeID); err != nil {
		return nil, err
	}
	return s.insertAssignment(ctx, in.UserID, role, in.ScopeKind, in.ScopeID, by)
}

// insertAssignment stores an assignment unless an identical one exists.
func (s *Service) insertAssignment(ctx context.Context, userID string, role *domain.Role, kind, scopeID, by string) (*domain.RoleAssignment, error) {
	cur, err := s.assigns.FindOneOrNil(ctx, bson.M{"userId": userID, "roleId": role.ID, "scopeKind": kind, "scopeId": scopeID})
	if err != nil {
		return nil, err
	}
	if cur != nil {
		return cur, nil
	}
	a := &domain.RoleAssignment{UserID: userID, RoleID: role.ID, RoleKey: role.Key, ScopeKind: kind, ScopeID: scopeID, GrantedBy: by}
	if err := s.assigns.Insert(ctx, a); err != nil {
		return nil, err
	}
	s.invalidate(userID)
	return a, nil
}

// EnsureAssignment is the system-level, idempotent variant used by other
// modules (e.g. courses assigning the teacher role); it skips escalation checks.
func (s *Service) EnsureAssignment(ctx context.Context, userID, roleKey, kind, scopeID, by string) error {
	role, err := s.roles.FindOne(ctx, bson.M{"key": roleKey})
	if err != nil {
		return err
	}
	_, err = s.insertAssignment(ctx, userID, role, kind, scopeID, by)
	return err
}

// RemoveAssignments removes matching assignments of a user (system-level).
func (s *Service) RemoveAssignments(ctx context.Context, userID, roleKey, kind, scopeID string) error {
	_, err := s.assigns.Raw(ctx, bson.M{"userId": userID, "roleKey": roleKey, "scopeKind": kind, "scopeId": scopeID},
		bson.M{"$set": bson.M{"deletedAt": nowUTC()}}, true)
	s.invalidate(userID)
	return err
}

// RemoveAssignmentByID removes one assignment; the last head cannot be removed.
func (s *Service) RemoveAssignmentByID(ctx context.Context, by, id string) (*domain.RoleAssignment, error) {
	a, err := s.assigns.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if a.RoleKey == domain.RoleHead {
		if !s.IsHead(ctx, by) {
			return nil, apperr.Forbidden("only the head can remove the head role")
		}
		n, err := s.assigns.Count(ctx, bson.M{"roleKey": domain.RoleHead})
		if err != nil {
			return nil, err
		}
		if n <= 1 {
			return nil, apperr.Conflict("the last head cannot be removed")
		}
	} else if role, err := s.roles.Get(ctx, a.RoleID); err == nil {
		if err := s.checkGrantable(ctx, by, role.Permissions, a.ScopeKind, a.ScopeID); err != nil {
			return nil, err
		}
	}
	if err := s.assigns.SoftDelete(ctx, id); err != nil {
		return nil, err
	}
	s.invalidate(a.UserID)
	return a, nil
}

// AddGrant gives a user one permission within a scope.
func (s *Service) AddGrant(ctx context.Context, by string, g domain.DirectGrant) (*domain.DirectGrant, error) {
	if err := validScope(g.ScopeKind, g.ScopeID); err != nil {
		return nil, err
	}
	def, ok := s.catalog[g.Permission]
	if !ok {
		return nil, apperr.Validation("unknown permission " + g.Permission)
	}
	allowed := false
	for _, k := range def.Scopes {
		allowed = allowed || k == g.ScopeKind
	}
	if !allowed {
		return nil, apperr.Validation("permission " + g.Permission + " does not support scope " + g.ScopeKind)
	}
	if err := s.checkGrantable(ctx, by, []string{g.Permission}, g.ScopeKind, g.ScopeID); err != nil {
		return nil, err
	}
	g.GrantedBy = by
	if err := s.grants.Insert(ctx, &g); err != nil {
		return nil, err
	}
	s.invalidate(g.UserID)
	return &g, nil
}

// RemoveGrant removes a direct grant (the remover must hold the permission).
func (s *Service) RemoveGrant(ctx context.Context, by, id string) (*domain.DirectGrant, error) {
	g, err := s.grants.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if err := s.checkGrantable(ctx, by, []string{g.Permission}, g.ScopeKind, g.ScopeID); err != nil {
		return nil, err
	}
	if err := s.grants.SoftDelete(ctx, id); err != nil {
		return nil, err
	}
	s.invalidate(g.UserID)
	return g, nil
}

// AssignmentView is an assignment enriched with its role name.
type AssignmentView struct {
	ID        string `json:"id"`
	RoleKey   string `json:"roleKey"`
	RoleName  string `json:"roleName"`
	ScopeKind string `json:"scopeKind"`
	ScopeID   string `json:"scopeId,omitempty"`
}

// AccessView lists a user's role assignments and direct grants.
type AccessView struct {
	Assignments []AssignmentView     `json:"assignments"`
	Grants      []domain.DirectGrant `json:"grants"`
}

// Access returns the roles and grants of a user.
func (s *Service) Access(ctx context.Context, userID string) (*AccessView, error) {
	assigns, err := s.assigns.Find(ctx, bson.M{"userId": userID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	grants, err := s.grants.Find(ctx, bson.M{"userId": userID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	out := &AccessView{Assignments: []AssignmentView{}, Grants: grants}
	for _, a := range assigns {
		name := a.RoleKey
		if r, err := s.roles.Get(ctx, a.RoleID); err == nil {
			name = r.Name
		}
		out.Assignments = append(out.Assignments, AssignmentView{ID: a.ID, RoleKey: a.RoleKey, RoleName: name, ScopeKind: a.ScopeKind, ScopeID: a.ScopeID})
	}
	return out, nil
}
