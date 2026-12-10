package rbac

import (
	"context"
	"testing"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
)

// serviceWith builds a Service whose permission cache is pre-filled, so the
// hierarchy rules can be tested without a database.
func serviceWith(users map[string][]entry) *Service {
	s := &Service{catalog: catalogIndex(), cache: map[string]cached{}}
	for id, es := range users {
		s.cache[id] = cached{at: time.Now(), entries: es}
	}
	return s
}

// orgEntry is an organisation-scoped grant of the given permissions.
func orgEntry(perms ...string) entry {
	m := map[string]bool{}
	for _, p := range perms {
		m[p] = true
	}
	return entry{perms: m, scopeKind: domain.ScopeOrg}
}

// headEntry is the organisation-wide wildcard grant of the head.
func headEntry() entry {
	return entry{perms: map[string]bool{"*": true}, all: true, scopeKind: domain.ScopeOrg}
}

// selfEntry is a self-scoped grant (what students and guardians hold).
func selfEntry(perms ...string) entry {
	e := orgEntry(perms...)
	e.scopeKind = domain.ScopeSelf
	return e
}

// hierarchyFixture returns a service with a head, a manager, a secretary, an
// accountant and a student.
func hierarchyFixture() *Service {
	return serviceWith(map[string][]entry{
		"head":       {headEntry()},
		"head2":      {headEntry()},
		"manager":    {orgEntry(domain.PermUsersView, domain.PermUsersUpdate, domain.PermUsersImpersonate)},
		"secretary":  {orgEntry(domain.PermUsersView)},
		"accountant": {orgEntry(domain.PermUsersView, domain.PermFinanceFees)},
		"student":    {selfEntry(domain.PermFinanceViewPay)},
	})
}

// TestCanManageUser covers the takeover scenario of the audit: a manager must
// never be able to edit, re-phone or deactivate the head.
func TestCanManageUser(t *testing.T) {
	s := hierarchyFixture()
	ctx := context.Background()
	cases := []struct {
		name          string
		actor, target string
		wantErr       bool
	}{
		{"head manages manager", "head", "manager", false},
		{"head manages another head", "head", "head2", false},
		{"manager cannot manage head", "manager", "head", true},
		{"manager manages secretary (subset of permissions)", "manager", "secretary", false},
		{"manager cannot manage accountant (finance permissions)", "manager", "accountant", true},
		{"manager manages a student (self scope is not a privilege)", "manager", "student", false},
		{"manager cannot edit itself", "manager", "manager", true},
		{"head may edit itself", "head", "head", false},
		{"empty actor", "", "student", true},
		{"empty target", "manager", "", true},
	}
	for _, c := range cases {
		err := s.CanManageUser(ctx, c.actor, c.target)
		if (err != nil) != c.wantErr {
			t.Errorf("%s: err=%v, wantErr=%v", c.name, err, c.wantErr)
		}
	}
	if err := s.CanManageUser(ctx, "manager", "head"); !apperr.Is(err, "hierarchy_violation") {
		t.Errorf("expected the hierarchy_violation code, got %v", err)
	}
}

// TestCanImpersonate verifies that nobody can act as the head and that an
// impersonation never widens the actor's permissions.
func TestCanImpersonate(t *testing.T) {
	s := hierarchyFixture()
	ctx := context.Background()
	cases := []struct {
		name          string
		actor, target string
		wantErr       bool
	}{
		{"head impersonates manager", "head", "manager", false},
		{"head cannot impersonate another head", "head", "head2", true},
		{"manager cannot impersonate head", "manager", "head", true},
		{"manager impersonates secretary", "manager", "secretary", false},
		{"manager cannot impersonate accountant", "manager", "accountant", true},
		{"nobody impersonates themselves", "manager", "manager", true},
	}
	for _, c := range cases {
		err := s.CanImpersonate(ctx, c.actor, c.target)
		if (err != nil) != c.wantErr {
			t.Errorf("%s: err=%v, wantErr=%v", c.name, err, c.wantErr)
		}
	}
}

// TestCanUsesCache checks the basic permission decision the hierarchy builds on.
func TestCanUsesCache(t *testing.T) {
	s := hierarchyFixture()
	ok, err := s.Can(context.Background(), "manager", domain.PermUsersUpdate, orgTarget())
	if err != nil || !ok {
		t.Fatalf("manager should hold users.update: %v %v", ok, err)
	}
	ok, _ = s.Can(context.Background(), "secretary", domain.PermUsersUpdate, orgTarget())
	if ok {
		t.Fatal("secretary must not hold users.update")
	}
}
