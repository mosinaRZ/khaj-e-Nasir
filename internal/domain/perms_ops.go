package domain

// Permission keys: live classes, communication, finance and payroll.
const (
	PermLiveHost          = "live.host"
	PermLiveJoin          = "live.join"
	PermLiveModerate      = "live.moderate"
	PermLiveBan           = "live.ban"
	PermRecordingsView    = "recordings.view"
	PermRecordingsDownload = "recordings.download"
	PermRecordingsPurge   = "recordings.purge"

	PermChatStartAny     = "chat.start_any"
	PermChatStartStaff   = "chat.start_staff"
	PermChatModerate     = "chat.moderate"
	PermAnnouncements    = "announcements.manage"
	PermSMSSingle        = "sms.send_single"
	PermSMSBulkService   = "sms.send_bulk_service"
	PermSMSBulkPromo     = "sms.send_bulk_promo"
	PermSMSBulkApprove   = "sms.bulk.approve"
	PermSMSTemplates     = "sms.templates.manage"
	PermSMSLogs          = "sms.logs.view"
	PermAdsManage        = "ads.manage"

	PermFinanceDashboard  = "finance.dashboard.view"
	PermFinanceFees       = "finance.fees.manage"
	PermFinanceRecordPay  = "finance.payments.record"
	PermFinanceViewPay    = "finance.payments.view"
	PermFinanceExpenses   = "finance.expenses.manage"
	PermFinanceReversal   = "finance.reversal.create"
	PermPayrollContracts  = "payroll.contracts.manage"
	PermPayrollCompute    = "payroll.run.compute"
	PermPayrollReview     = "payroll.run.review"
	PermPayrollDecide     = "payroll.run.decide"
	PermPayrollAdjust     = "payroll.adjustments.manage"
	PermPayslipsView      = "payroll.payslips.view"
)
