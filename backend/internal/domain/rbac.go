package domain

import "khajenasir-man/internal/platform/mongox"

// Permission scope kinds.
const (
	ScopeOrg    = "org"
	ScopeCourse = "course"
	ScopeSelf   = "self"
)

// System role keys.
const (
	RoleHead       = "head"
	RoleManager    = "manager"
	RoleTeacher    = "teacher"
	RoleMonitor    = "monitor"
	RoleAccountant = "accountant"
	RoleSecretary  = "secretary"
	RoleSupport    = "support"
	RoleStudent    = "student"
	RoleGuardian   = "guardian"
)

// Role is a named set of permissions. Permissions may contain "*" (all).
type Role struct {
	mongox.Base `bson:",inline"`
	Key         string   `bson:"key" json:"key"`
	Name        string   `bson:"name" json:"name"`
	Description string   `bson:"description,omitempty" json:"description,omitempty"`
	Permissions []string `bson:"permissions" json:"permissions"`
	System      bool     `bson:"system" json:"system"`
}

// RoleAssignment gives a user a role within a scope.
type RoleAssignment struct {
	mongox.Base `bson:",inline"`
	UserID      string `bson:"userId" json:"userId"`
	RoleID      string `bson:"roleId" json:"roleId"`
	RoleKey     string `bson:"roleKey" json:"roleKey"`
	ScopeKind   string `bson:"scopeKind" json:"scopeKind"`
	ScopeID     string `bson:"scopeId,omitempty" json:"scopeId,omitempty"`
	GrantedBy   string `bson:"grantedBy,omitempty" json:"grantedBy,omitempty"`
}

// DirectGrant gives a user a single permission within a scope.
type DirectGrant struct {
	mongox.Base `bson:",inline"`
	UserID      string `bson:"userId" json:"userId"`
	Permission  string `bson:"permission" json:"permission"`
	ScopeKind   string `bson:"scopeKind" json:"scopeKind"`
	ScopeID     string `bson:"scopeId,omitempty" json:"scopeId,omitempty"`
	GrantedBy   string `bson:"grantedBy,omitempty" json:"grantedBy,omitempty"`
}
