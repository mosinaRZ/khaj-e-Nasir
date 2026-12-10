package rbac

import "khajenasir-man/internal/domain"

// academicCatalog lists course, session, attendance, grading, scoring and exam permissions.
func academicCatalog() []PermDef {
	return []PermDef{
		{Key: domain.PermCoursesView, Desc: "View courses", Scopes: sOCS},
		{Key: domain.PermCoursesCreate, Desc: "Create courses", Scopes: sO},
		{Key: domain.PermCoursesUpdate, Desc: "Edit course details", Scopes: sOC},
		{Key: domain.PermCoursesArchive, Desc: "Archive courses", Scopes: sO},
		{Key: domain.PermCoursesMembers, Desc: "Add or remove course members", Scopes: sOC},
		{Key: domain.PermCoursesTeachers, Desc: "Assign teachers", Scopes: sO},
		{Key: domain.PermCoursesMonitors, Desc: "Assign class monitors", Scopes: sOC},
		{Key: domain.PermCoursesSchedule, Desc: "Manage schedule patterns and generate sessions", Scopes: sOC},
		{Key: domain.PermCoursesTopics, Desc: "Edit session topics", Scopes: sOC},
		{Key: domain.PermCoursesConflictForce, Desc: "Override room/teacher conflicts", Scopes: sO, Sensitive: true},
		{Key: domain.PermSessionsUpdate, Desc: "Edit session time, room, mode", Scopes: sOC},
		{Key: domain.PermSessionsSuspend, Desc: "Suspend sessions", Scopes: sOC},
		{Key: domain.PermSessionsCancel, Desc: "Cancel sessions", Scopes: sOC},
		{Key: domain.PermSessionsNotHeld, Desc: "Mark sessions as not held", Scopes: sOC},
		{Key: domain.PermSessionsMakeup, Desc: "Create makeup sessions", Scopes: sOC},
		{Key: domain.PermAttendanceRecord, Desc: "Record attendance", Scopes: sOC},
		{Key: domain.PermAttendanceEdit, Desc: "Edit attendance after the edit window", Scopes: sOC},
		{Key: domain.PermAttendanceView, Desc: "View attendance", Scopes: sOCS},
		{Key: domain.PermAbsenceNotices, Desc: "View absence notices", Scopes: sOC},
		{Key: domain.PermAssignmentsManage, Desc: "Create and edit assignments", Scopes: sOC},
		{Key: domain.PermAssignmentsView, Desc: "View assignments", Scopes: sOCS},
		{Key: domain.PermGradesRecord, Desc: "Record grades", Scopes: sOC},
		{Key: domain.PermGradesEdit, Desc: "Edit recorded grades", Scopes: sOC},
		{Key: domain.PermGradesView, Desc: "View grades", Scopes: sOCS},
		{Key: domain.PermExamsManage, Desc: "Manage in-person exams and reminders", Scopes: sOC},
		{Key: domain.PermExamsView, Desc: "View exams", Scopes: sOCS},
		{Key: domain.PermScoresGive, Desc: "Give positive/negative points", Scopes: sOC},
		{Key: domain.PermScoresReverse, Desc: "Reverse a score entry", Scopes: sOC},
		{Key: domain.PermScoresView, Desc: "View scores", Scopes: sOCS},
		{Key: domain.PermScoringRulesManage, Desc: "Manage automatic scoring rules", Scopes: sO},
		{Key: domain.PermScoringEvents, Desc: "Manage score events (multipliers)", Scopes: sO},
		{Key: domain.PermLeaderboardView, Desc: "View the leaderboard", Scopes: sOS, SelfOrg: true},
	}
}
