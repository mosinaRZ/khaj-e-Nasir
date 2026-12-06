package rbac

import (
	"context"
	"regexp"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/mongox"
)

// roleKeyRe restricts custom role keys.
var roleKeyRe = regexp.MustCompile(`^[a-z][a-z0-9_]{1,30}$`)

// nowUTC returns the current UTC time (small helper for update documents).
func nowUTC() time.Time { return time.Now().UTC() }

// RoleInput is the payload to create or update a role.
type RoleInput struct {
	Key         string   `json:"key"`
	Name        string   `json:"name"`
	Description string   `json:"description"`
	Permissions []string `json:"permissions"`
}

// ListRoles returns all roles ordered by name.
func (s *Service) ListRoles(ctx context.Context) ([]domain.Role, error) {
	return s.roles.Find(ctx, bson.M{}, mongox.FindOpts{Sort: bson.D{{Key: "name", Value: 1}}})
}

// CreateRole creates a custom role; the creator must hold every permission in it.
func (s *Service) CreateRole(ctx context.Context, by string, in RoleInput) (*domain.Role, error) {
	if !roleKeyRe.MatchString(in.Key) || in.Name == "" {
		return nil, apperr.Validation("role key (a-z, 0-9, _) and name are required")
	}
	if err := s.checkGrantable(ctx, by, in.Permissions, domain.ScopeOrg, ""); err != nil {
		return nil, err
	}
	r := &domain.Role{Key: in.Key, Name: in.Name, Description: in.Description, Permissions: dedupe(in.Permissions)}
	r.CreatedBy = by
	if err := s.roles.Insert(ctx, r); err != nil {
		return nil, err
	}
	return r, nil
}

// UpdateRole replaces a role's name, description and permissions.
func (s *Service) UpdateRole(ctx context.Context, by, id string, in RoleInput) (*domain.Role, error) {
	r, err := s.roles.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if r.Key == domain.RoleHead {
		return nil, apperr.Forbidden("the head role cannot be modified")
	}
	if err := s.checkGrantable(ctx, by, in.Permissions, domain.ScopeOrg, ""); err != nil {
		return nil, err
	}
	set := bson.M{"permissions": dedupe(in.Permissions), "description": in.Description}
	if in.Name != "" {
		set["name"] = in.Name
	}
	if err := s.roles.Update(ctx, id, set); err != nil {
		return nil, err
	}
	s.invalidate("")
	return s.roles.Get(ctx, id)
}

// DeleteRole removes a custom role that is not assigned to anyone.
func (s *Service) DeleteRole(ctx context.Context, id string) error {
	r, err := s.roles.Get(ctx, id)
	if err != nil {
		return err
	}
	if r.System {
		return apperr.Forbidden("system roles cannot be deleted")
	}
	used, err := s.assigns.Exists(ctx, bson.M{"roleId": id})
	if err != nil {
		return err
	}
	if used {
		return apperr.Conflict("the role is still assigned to users")
	}
	return s.roles.SoftDelete(ctx, id)
}

// dedupe removes duplicate strings preserving order.
func dedupe(in []string) []string {
	seen := map[string]bool{}
	out := make([]string, 0, len(in))
	for _, v := range in {
		if !seen[v] {
			seen[v] = true
			out = append(out, v)
		}
	}
	return out
}

// Seed creates the default roles that do not exist yet (existing roles are
// never overwritten so the head's edits survive restarts).
func (s *Service) Seed(ctx context.Context) error {
	for _, r := range DefaultRoles() {
		cur, err := s.roles.FindOneOrNil(ctx, bson.M{"key": r.Key})
		if err != nil {
			return err
		}
		if cur != nil {
			continue
		}
		r.System = true
		if err := s.roles.Insert(ctx, &r); err != nil {
			return err
		}
	}
	return nil
}

// Subscribe registers event handlers: new students/guardians automatically
// get their self-scoped role.
func (s *Service) Subscribe(bus *events.Bus) {
	bus.Subscribe(events.TopicUserCreated, func(ctx context.Context, payload any) error {
		p, ok := payload.(events.UserCreated)
		if !ok {
			return nil
		}
		switch domain.UserKind(p.Kind) {
		case domain.KindStudent:
			return s.EnsureAssignment(ctx, p.UserID, domain.RoleStudent, domain.ScopeSelf, "", "system")
		case domain.KindGuardian:
			return s.EnsureAssignment(ctx, p.UserID, domain.RoleGuardian, domain.ScopeSelf, "", "system")
		}
		return nil
	})
}
