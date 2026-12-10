package rbac

import "khajenasir-man/internal/domain"

// coreCatalog lists user, access-control, setup, report and security permissions.
func coreCatalog() []PermDef {
	return []PermDef{
		{Key: domain.PermUsersView, Desc: "View users (without sensitive fields)", Scopes: sOC},
		{Key: domain.PermUsersViewSensitive, Desc: "View national ID and birth date", Scopes: sO, Sensitive: true},
		{Key: domain.PermUsersCreate, Desc: "Create users", Scopes: sO},
		{Key: domain.PermUsersUpdate, Desc: "Edit user information", Scopes: sO},
		{Key: domain.PermUsersDeactivate, Desc: "Activate or deactivate accounts", Scopes: sO},
		{Key: domain.PermUsersRelations, Desc: "Manage guardian-student relations", Scopes: sO},
		{Key: domain.PermUsersImpersonate, Desc: "Log in as another user", Scopes: sO, Sensitive: true},
		{Key: domain.PermDevicesView, Desc: "View devices of other accounts", Scopes: sO},
		{Key: domain.PermDevicesRevoke, Desc: "Force-logout devices of other accounts", Scopes: sO},
		{Key: domain.PermRolesView, Desc: "View roles and permissions", Scopes: sO},
		{Key: domain.PermRolesManage, Desc: "Create, edit and delete roles", Scopes: sO, Sensitive: true},
		{Key: domain.PermGrantsAssign, Desc: "Assign roles and permissions to users", Scopes: sOC, Sensitive: true},
		{Key: domain.PermAuditView, Desc: "View the audit log", Scopes: sO, Sensitive: true},
		{Key: domain.PermRoomsManage, Desc: "Manage rooms", Scopes: sO},
		{Key: domain.PermTermsManage, Desc: "Manage terms", Scopes: sO},
		{Key: domain.PermHolidaysManage, Desc: "Manage holidays", Scopes: sO},
		{Key: domain.PermSettingsManage, Desc: "Manage application settings", Scopes: sO},
		{Key: domain.PermReportsView, Desc: "View statistics and reports", Scopes: sOCS},
		{Key: domain.PermReportsExport, Desc: "Export reports (CSV)", Scopes: sOCS},
		{Key: domain.PermSecurityView, Desc: "View the security dashboard", Scopes: sO, Sensitive: true},
		{Key: domain.PermSecurityRevoke, Desc: "Revoke any session", Scopes: sO, Sensitive: true},
		{Key: domain.PermSecurityUnlock, Desc: "Unlock locked accounts", Scopes: sO, Sensitive: true},
	}
}
