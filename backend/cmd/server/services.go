package main

import (
	"log/slog"

	"khajenasir-man/internal/config"
	"khajenasir-man/internal/modules/ads"
	"khajenasir-man/internal/modules/announcements"
	"khajenasir-man/internal/modules/appmeta"
	"khajenasir-man/internal/modules/attendance"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/modules/auth"
	"khajenasir-man/internal/modules/calendar"
	"khajenasir-man/internal/modules/courses"
	"khajenasir-man/internal/modules/datasync"
	"khajenasir-man/internal/modules/exams"
	"khajenasir-man/internal/modules/finance"
	"khajenasir-man/internal/modules/grading"
	"khajenasir-man/internal/modules/jobs"
	"khajenasir-man/internal/modules/live"
	"khajenasir-man/internal/modules/messaging"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/overview"
	"khajenasir-man/internal/modules/payroll"
	"khajenasir-man/internal/modules/rbac"
	"khajenasir-man/internal/modules/recordings"
	"khajenasir-man/internal/modules/reports"
	"khajenasir-man/internal/modules/scheduling"
	"khajenasir-man/internal/modules/scoring"
	"khajenasir-man/internal/modules/security"
	"khajenasir-man/internal/modules/sessions"
	"khajenasir-man/internal/modules/settings"
	"khajenasir-man/internal/modules/sms"
	"khajenasir-man/internal/modules/users"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/livekit"
	"khajenasir-man/internal/platform/mongox"
	"khajenasir-man/internal/platform/storage"
)

// Services is the composition root: every module service, constructed once
// and wired with narrow interfaces (see the buildX functions).
type Services struct {
	Cfg   *config.Config
	Log   *slog.Logger
	Mongo *mongox.Client
	Bus   *events.Bus

	UploadFiles    *storage.Local
	RecordingFiles *storage.Local
	LK             *livekit.Client

	Audit    *audit.Service
	Settings *settings.Service
	Users    *users.Service
	RBAC     *rbac.Service
	Auth     *auth.Service
	Notif    *notifications.Service
	SMS      *sms.Service
	Jobs     *jobs.Scheduler
	Checker  *scheduling.Checker

	Courses    *courses.Service
	Sessions   *sessions.Service
	Attendance *attendance.Service
	Scoring    *scoring.Service
	Grading    *grading.Service
	Exams      *exams.Service

	Live       *live.Service
	Recordings *recordings.Service
	Messaging  *messaging.Service
	Announce   *announcements.Service
	Ads        *ads.Service
	Finance    *finance.Service
	Payroll    *payroll.Service
	Reports    *reports.Service
	Security   *security.Service
	AppMeta    *appmeta.Service
	Sync       *datasync.Service
	Calendar   *calendar.Service
	Overview   *overview.Service
}
