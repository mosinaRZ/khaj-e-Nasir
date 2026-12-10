// Package rbac implements roles, scoped permission grants and the
// authorization decision (Can). Permissions are checked server-side for
// every request; a permission always has a scope (org, course or self) and
// nobody can grant a permission they do not hold themselves.
package rbac

import "khajenasir-man/internal/domain"

// PermDef describes one permission in the catalogue.
type PermDef struct {
	Key       string   `json:"key"`
	Desc      string   `json:"description"`
	Scopes    []string `json:"scopes"`
	Sensitive bool     `json:"sensitive"`
	// SelfOrg lets holders of a self-scoped grant use the permission on
	// organisation-level targets (e.g. viewing the public leaderboard).
	SelfOrg bool `json:"selfOrg,omitempty"`
}

// Shorthand scope sets used by the catalogue files.
var (
	sO   = []string{domain.ScopeOrg}
	sOC  = []string{domain.ScopeOrg, domain.ScopeCourse}
	sOCS = []string{domain.ScopeOrg, domain.ScopeCourse, domain.ScopeSelf}
	sOS  = []string{domain.ScopeOrg, domain.ScopeSelf}
	sCS  = []string{domain.ScopeCourse, domain.ScopeSelf}
	sC   = []string{domain.ScopeCourse}
	sS   = []string{domain.ScopeSelf}
)

// Catalog returns the complete permission catalogue.
func Catalog() []PermDef {
	out := make([]PermDef, 0, 100)
	out = append(out, coreCatalog()...)
	out = append(out, academicCatalog()...)
	out = append(out, opsCatalog()...)
	return out
}

// catalogIndex returns the catalogue keyed by permission key.
func catalogIndex() map[string]PermDef {
	idx := map[string]PermDef{}
	for _, p := range Catalog() {
		idx[p.Key] = p
	}
	return idx
}
