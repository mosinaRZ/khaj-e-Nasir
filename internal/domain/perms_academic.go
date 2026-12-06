package domain

// Permission keys: courses, sessions, attendance, grading, scoring and exams.
const (
	PermCoursesView           = "courses.view"
	PermCoursesCreate         = "courses.create"
	PermCoursesUpdate         = "courses.update"
	PermCoursesArchive        = "courses.archive"
	PermCoursesMembers        = "courses.members.manage"
	PermCoursesTeachers       = "courses.teachers.assign"
	PermCoursesMonitors       = "courses.monitor.assign"
	PermCoursesSchedule       = "courses.schedule.manage"
	PermCoursesTopics         = "courses.topics.manage"
	PermCoursesConflictForce  = "courses.conflict.override"
	PermSessionsUpdate        = "sessions.update"
	PermSessionsSuspend       = "sessions.suspend"
	PermSessionsCancel        = "sessions.cancel"
	PermSessionsNotHeld       = "sessions.mark_not_held"
	PermSessionsMakeup        = "sessions.makeup.create"

	PermAttendanceRecord = "attendance.record"
	PermAttendanceEdit   = "attendance.edit"
	PermAttendanceView   = "attendance.view"
	PermAbsenceNotices   = "absence_notices.view"

	PermAssignmentsManage = "assignments.manage"
	PermAssignmentsView   = "assignments.view"
	PermGradesRecord      = "grades.record"
	PermGradesEdit        = "grades.edit"
	PermGradesView        = "grades.view"
	PermExamsManage       = "exams.manage"
	PermExamsView         = "exams.view"

	PermScoresGive         = "scores.give"
	PermScoresReverse      = "scores.reverse"
	PermScoresView         = "scores.view"
	PermScoringRulesManage = "scoring.rules.manage"
	PermScoringEvents      = "scoring.events.manage"
	PermLeaderboardView    = "leaderboard.view"
)
