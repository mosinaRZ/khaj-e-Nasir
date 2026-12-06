package domain

// Permission keys: users, access control and organisation setup.
const (
	PermUsersView          = "users.view"
	PermUsersViewSensitive = "users.view_sensitive"
	PermUsersCreate        = "users.create"
	PermUsersUpdate        = "users.update"
	PermUsersDeactivate    = "users.deactivate"
	PermUsersRelations     = "users.relations.manage"
	PermUsersImpersonate   = "users.impersonate"
	PermDevicesView        = "devices.view"
	PermDevicesRevoke      = "devices.revoke"

	PermRolesView    = "roles.view"
	PermRolesManage  = "roles.manage"
	PermGrantsAssign = "grants.assign"
	PermAuditView    = "audit.view"

	PermRoomsManage     = "rooms.manage"
	PermTermsManage     = "terms.manage"
	PermHolidaysManage  = "holidays.manage"
	PermSettingsManage  = "settings.manage"
	PermReportsView     = "reports.view"
	PermReportsExport   = "reports.export"
	PermSecurityView    = "security.dashboard.view"
	PermSecurityRevoke  = "security.sessions.revoke"
	PermSecurityUnlock  = "security.lockouts.manage"
)
