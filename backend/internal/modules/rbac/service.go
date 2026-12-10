package rbac

import (
	"context"
	"sync"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/mongox"
)

// Guardianship answers guardian-student questions (implemented by users).
type Guardianship interface {
	IsGuardianOf(ctx context.Context, guardianID, studentID string) bool
	ChildrenOf(ctx context.Context, guardianID string) ([]string, error)
}

// Membership answers course membership questions (implemented by courses).
type Membership interface {
	IsMember(ctx context.Context, courseID, personID string) bool
}

// cacheTTL is how long a user's effective permissions are cached.
const cacheTTL = 15 * time.Second

// entry is one effective grant: a permission set within a scope.
type entry struct {
	perms     map[string]bool
	all       bool
	scopeKind string
	scopeID   string
}

// has reports whether the entry carries the permission.
func (e entry) has(perm string) bool { return e.all || e.perms[perm] }

// cached holds computed entries for a user.
type cached struct {
	at      time.Time
	entries []entry
}

// Service implements roles, grants and authorization decisions.
type Service struct {
	roles   *mongox.Store[domain.Role]
	assigns *mongox.Store[domain.RoleAssignment]
	grants  *mongox.Store[domain.DirectGrant]
	catalog map[string]PermDef
	guard   Guardianship
	member  Membership

	mu    sync.Mutex
	cache map[string]cached
}

// NewService creates the RBAC service.
func NewService(c *mongox.Client) *Service {
	return &Service{
		roles:   mongox.NewStore[domain.Role](c.DB, domain.ColRoles),
		assigns: mongox.NewStore[domain.RoleAssignment](c.DB, domain.ColRoleAssigns),
		grants:  mongox.NewStore[domain.DirectGrant](c.DB, domain.ColGrants),
		catalog: catalogIndex(),
		cache:   map[string]cached{},
	}
}

// SetGuardianship wires the guardian lookup (after construction, to avoid cycles).
func (s *Service) SetGuardianship(g Guardianship) { s.guard = g }

// SetMembership wires the course membership lookup.
func (s *Service) SetMembership(m Membership) { s.member = m }

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.roles.Col(), mongox.UniqueLive("key")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.assigns.Col(), mongox.Idx("userId"), mongox.Idx("roleKey")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.grants.Col(), mongox.Idx("userId"))
}

// invalidate drops cached permissions for a user (empty = everyone).
func (s *Service) invalidate(userID string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if userID == "" {
		s.cache = map[string]cached{}
		return
	}
	delete(s.cache, userID)
}

// effective returns the user's grant entries (cached for a short time).
func (s *Service) effective(ctx context.Context, userID string) ([]entry, error) {
	s.mu.Lock()
	if c, ok := s.cache[userID]; ok && time.Since(c.at) < cacheTTL {
		s.mu.Unlock()
		return c.entries, nil
	}
	s.mu.Unlock()
	entries, err := s.load(ctx, userID)
	if err != nil {
		return nil, err
	}
	s.mu.Lock()
	s.cache[userID] = cached{at: time.Now(), entries: entries}
	s.mu.Unlock()
	return entries, nil
}

// load builds the grant entries of a user from assignments and direct grants.
func (s *Service) load(ctx context.Context, userID string) ([]entry, error) {
	assigns, err := s.assigns.Find(ctx, bson.M{"userId": userID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	ids := make([]string, 0, len(assigns))
	for _, a := range assigns {
		ids = append(ids, a.RoleID)
	}
	roles, err := s.roles.GetMany(ctx, ids)
	if err != nil {
		return nil, err
	}
	byID := make(map[string]domain.Role, len(roles))
	for _, r := range roles {
		byID[r.ID] = r
	}
	var out []entry
	for _, a := range assigns {
		r, ok := byID[a.RoleID]
		if !ok {
			continue
		}
		e := entry{perms: map[string]bool{}, scopeKind: a.ScopeKind, scopeID: a.ScopeID}
		for _, p := range r.Permissions {
			if p == "*" {
				e.all = true
			}
			e.perms[p] = true
		}
		out = append(out, e)
	}
	grants, err := s.grants.Find(ctx, bson.M{"userId": userID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	for _, g := range grants {
		out = append(out, entry{perms: map[string]bool{g.Permission: true}, scopeKind: g.ScopeKind, scopeID: g.ScopeID})
	}
	return out, nil
}

// Can implements authctx.Authorizer: it reports whether the user holds the
// permission for the target through any role assignment or direct grant.
func (s *Service) Can(ctx context.Context, userID, perm string, t authctx.Target) (bool, error) {
	entries, err := s.effective(ctx, userID)
	if err != nil {
		return false, err
	}
	for _, e := range entries {
		if !e.has(perm) || !s.scopeAllows(e, perm) {
			continue
		}
		if s.covers(ctx, e, userID, perm, t) {
			return true, nil
		}
	}
	return false, nil
}

// scopeAllows checks that the permission may be exercised in the entry's scope
// kind according to the catalogue (wildcard entries are unrestricted).
func (s *Service) scopeAllows(e entry, perm string) bool {
	if e.all {
		return true
	}
	def, ok := s.catalog[perm]
	if !ok {
		return false
	}
	for _, k := range def.Scopes {
		if k == e.scopeKind {
			return true
		}
	}
	return false
}

// covers reports whether an entry's scope covers the requested target.
func (s *Service) covers(ctx context.Context, e entry, userID, perm string, t authctx.Target) bool {
	switch e.scopeKind {
	case domain.ScopeOrg:
		return true
	case domain.ScopeCourse:
		if t.Kind == "course" {
			return t.ID == e.scopeID
		}
		return t.Kind == "person" && s.member != nil && s.member.IsMember(ctx, e.scopeID, t.ID)
	case domain.ScopeSelf:
		switch t.Kind {
		case "person":
			return t.ID == userID || (s.guard != nil && s.guard.IsGuardianOf(ctx, userID, t.ID))
		case "course":
			return s.selfInCourse(ctx, userID, t.ID)
		case "org":
			return s.catalog[perm].SelfOrg
		}
	}
	return false
}

// selfInCourse reports whether the user, or one of their children, is a member of the course.
func (s *Service) selfInCourse(ctx context.Context, userID, courseID string) bool {
	if s.member == nil {
		return false
	}
	if s.member.IsMember(ctx, courseID, userID) {
		return true
	}
	if s.guard == nil {
		return false
	}
	kids, err := s.guard.ChildrenOf(ctx, userID)
	if err != nil {
		return false
	}
	for _, k := range kids {
		if s.member.IsMember(ctx, courseID, k) {
			return true
		}
	}
	return false
}

// IsHead reports whether the user holds an organisation-wide wildcard role.
func (s *Service) IsHead(ctx context.Context, userID string) bool {
	entries, err := s.effective(ctx, userID)
	if err != nil {
		return false
	}
	for _, e := range entries {
		if e.all && e.scopeKind == domain.ScopeOrg {
			return true
		}
	}
	return false
}

// HasRole reports whether the user has any assignment of one of the role keys.
func (s *Service) HasRole(ctx context.Context, userID string, keys ...string) (bool, error) {
	return s.assigns.Exists(ctx, bson.M{"userId": userID, "roleKey": bson.M{"$in": keys}})
}

// orgTarget returns the organisation-wide target (shorthand for handlers).
func orgTarget() authctx.Target { return authctx.Org() }
