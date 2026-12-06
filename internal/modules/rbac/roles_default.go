package rbac

import "khajenasir-man/internal/domain"

// studentPerms are the permissions of students and guardians (self scope).
var studentPerms = []string{
	domain.PermCoursesView, domain.PermAttendanceView, domain.PermAssignmentsView, domain.PermGradesView,
	domain.PermExamsView, domain.PermScoresView, domain.PermLeaderboardView, domain.PermFinanceViewPay,
	domain.PermPayslipsView, domain.PermLiveJoin, domain.PermRecordingsView, domain.PermRecordingsDownload,
	domain.PermChatStartStaff, domain.PermReportsView,
}

// DefaultRoles returns the factory role templates (editable by the head,
// except the head role itself). They are created once by Seed.
func DefaultRoles() []domain.Role {
	return []domain.Role{
		{Key: domain.RoleHead, Name: "Head", Permissions: []string{"*"}},
		{Key: domain.RoleManager, Name: "Manager", Permissions: []string{
			domain.PermUsersView, domain.PermUsersCreate, domain.PermUsersUpdate, domain.PermUsersDeactivate,
			domain.PermUsersRelations, domain.PermDevicesView, domain.PermRoomsManage,
			domain.PermCoursesView, domain.PermCoursesCreate, domain.PermCoursesUpdate, domain.PermCoursesArchive,
			domain.PermCoursesMembers, domain.PermCoursesTeachers, domain.PermCoursesMonitors,
			domain.PermCoursesSchedule, domain.PermCoursesTopics, domain.PermSessionsUpdate,
			domain.PermSessionsSuspend, domain.PermSessionsCancel, domain.PermSessionsNotHeld,
			domain.PermSessionsMakeup, domain.PermAttendanceRecord, domain.PermAttendanceEdit,
			domain.PermAttendanceView, domain.PermAbsenceNotices, domain.PermAssignmentsManage,
			domain.PermAssignmentsView, domain.PermGradesRecord, domain.PermGradesEdit, domain.PermGradesView,
			domain.PermExamsManage, domain.PermExamsView, domain.PermScoresGive, domain.PermScoresReverse,
			domain.PermScoresView, domain.PermLeaderboardView, domain.PermLiveHost, domain.PermLiveJoin,
			domain.PermLiveModerate, domain.PermLiveBan, domain.PermRecordingsView, domain.PermRecordingsDownload,
			domain.PermChatStartAny, domain.PermAnnouncements, domain.PermSMSSingle, domain.PermSMSBulkService,
			domain.PermAdsManage, domain.PermReportsView, domain.PermReportsExport,
		}},
		{Key: domain.RoleTeacher, Name: "Teacher", Permissions: []string{
			domain.PermCoursesView, domain.PermCoursesTopics, domain.PermUsersView, domain.PermAttendanceRecord,
			domain.PermAttendanceEdit, domain.PermAttendanceView, domain.PermAbsenceNotices,
			domain.PermAssignmentsManage, domain.PermAssignmentsView, domain.PermGradesRecord, domain.PermGradesEdit,
			domain.PermGradesView, domain.PermExamsManage, domain.PermExamsView, domain.PermScoresGive,
			domain.PermScoresView, domain.PermLiveHost, domain.PermLiveModerate, domain.PermLiveBan,
			domain.PermRecordingsView, domain.PermRecordingsDownload, domain.PermChatStartAny,
			domain.PermAnnouncements, domain.PermSMSSingle, domain.PermSMSBulkService, domain.PermReportsView,
		}},
		{Key: domain.RoleMonitor, Name: "Class monitor", Permissions: []string{
			domain.PermCoursesView, domain.PermAttendanceRecord, domain.PermAttendanceView, domain.PermAnnouncements,
		}},
		{Key: domain.RoleAccountant, Name: "Accountant", Permissions: []string{
			domain.PermFinanceDashboard, domain.PermFinanceFees, domain.PermFinanceRecordPay, domain.PermFinanceViewPay,
			domain.PermFinanceExpenses, domain.PermFinanceReversal, domain.PermPayrollCompute, domain.PermPayrollReview,
			domain.PermUsersView, domain.PermReportsView,
		}},
		{Key: domain.RoleSecretary, Name: "Secretary", Permissions: []string{
			domain.PermUsersCreate, domain.PermUsersView, domain.PermCoursesView, domain.PermCoursesMembers,
			domain.PermSMSSingle, domain.PermAdsManage,
		}},
		{Key: domain.RoleSupport, Name: "Support", Permissions: []string{
			domain.PermUsersView, domain.PermDevicesView, domain.PermDevicesRevoke, domain.PermChatModerate,
		}},
		{Key: domain.RoleStudent, Name: "Student", Permissions: studentPerms},
		{Key: domain.RoleGuardian, Name: "Guardian", Permissions: studentPerms},
	}
}
