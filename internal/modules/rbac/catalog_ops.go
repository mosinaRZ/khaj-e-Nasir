package rbac

import "khajenasir-man/internal/domain"

// opsCatalog lists live-class, communication, finance and payroll permissions.
func opsCatalog() []PermDef {
	return []PermDef{
		{Key: domain.PermLiveHost, Desc: "Host live classes", Scopes: sOC},
		{Key: domain.PermLiveJoin, Desc: "Join live classes", Scopes: sCS},
		{Key: domain.PermLiveModerate, Desc: "Moderate participants during a class", Scopes: sC},
		{Key: domain.PermLiveBan, Desc: "Ban users from live sessions", Scopes: sOC},
		{Key: domain.PermRecordingsView, Desc: "View recordings", Scopes: sCS},
		{Key: domain.PermRecordingsDownload, Desc: "Download recordings", Scopes: sCS},
		{Key: domain.PermRecordingsPurge, Desc: "Purge recordings manually", Scopes: sO, Sensitive: true},
		{Key: domain.PermChatStartAny, Desc: "Start a chat with any user", Scopes: sOC},
		{Key: domain.PermChatStartStaff, Desc: "Start a chat with teachers/managers", Scopes: sOS, SelfOrg: true},
		{Key: domain.PermChatModerate, Desc: "Read and close conversations for moderation", Scopes: sO, Sensitive: true},
		{Key: domain.PermAnnouncements, Desc: "Publish announcements", Scopes: sOC},
		{Key: domain.PermSMSSingle, Desc: "Send single SMS", Scopes: sOC},
		{Key: domain.PermSMSBulkService, Desc: "Send bulk service SMS", Scopes: sOC},
		{Key: domain.PermSMSBulkPromo, Desc: "Send bulk promotional SMS", Scopes: sO},
		{Key: domain.PermSMSBulkApprove, Desc: "Approve bulk SMS batches", Scopes: sO},
		{Key: domain.PermSMSTemplates, Desc: "Manage SMS templates", Scopes: sO},
		{Key: domain.PermSMSLogs, Desc: "View SMS logs", Scopes: sO},
		{Key: domain.PermAdsManage, Desc: "Manage course ads", Scopes: sO},
		{Key: domain.PermFinanceDashboard, Desc: "View the finance dashboard", Scopes: sO, Sensitive: true},
		{Key: domain.PermFinanceFees, Desc: "Define fees, installments and discounts", Scopes: sO, Sensitive: true},
		{Key: domain.PermFinanceRecordPay, Desc: "Record received payments", Scopes: sO, Sensitive: true},
		{Key: domain.PermFinanceViewPay, Desc: "View payments and balances", Scopes: sOS, Sensitive: true},
		{Key: domain.PermFinanceExpenses, Desc: "Record expenses", Scopes: sO, Sensitive: true},
		{Key: domain.PermFinanceReversal, Desc: "Create corrective (reversal) entries", Scopes: sO, Sensitive: true},
		{Key: domain.PermPayrollContracts, Desc: "Manage staff contracts", Scopes: sO, Sensitive: true},
		{Key: domain.PermPayrollCompute, Desc: "Generate payroll drafts", Scopes: sO, Sensitive: true},
		{Key: domain.PermPayrollReview, Desc: "Review payroll drafts", Scopes: sO, Sensitive: true},
		{Key: domain.PermPayrollDecide, Desc: "Approve/reject/edit payroll (final)", Scopes: sO, Sensitive: true},
		{Key: domain.PermPayrollAdjust, Desc: "Add bonuses and deductions", Scopes: sO, Sensitive: true},
		{Key: domain.PermPayslipsView, Desc: "View payslips", Scopes: sOS, Sensitive: true},
	}
}
