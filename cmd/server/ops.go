package main

import (
	"khajenasir-man/internal/modules/ads"
	"khajenasir-man/internal/modules/announcements"
	"khajenasir-man/internal/modules/appmeta"
	"khajenasir-man/internal/modules/calendar"
	"khajenasir-man/internal/modules/datasync"
	"khajenasir-man/internal/modules/finance"
	"khajenasir-man/internal/modules/live"
	"khajenasir-man/internal/modules/messaging"
	"khajenasir-man/internal/modules/overview"
	"khajenasir-man/internal/modules/payroll"
	"khajenasir-man/internal/modules/recordings"
	"khajenasir-man/internal/modules/reports"
	"khajenasir-man/internal/modules/security"
)

// buildOps constructs live classes, recordings, communication, finance,
// payroll, reports, security, sync, calendar and the overview read model.
func (s *Services) buildOps() {
	mc := s.Mongo
	s.Live = live.NewService(mc, s.LK, s.Cfg.LiveKit, s.Sessions, s.Courses, s.Users)
	s.Recordings = recordings.NewService(mc, recordings.Deps{
		Sessions: s.Sessions, Courses: s.Courses, Guardians: s.Users, Notifier: s.Notif,
		Settings: s.Settings, Scheduler: s.Jobs, Files: s.RecordingFiles,
	})
	s.Recordings.Subscribe(s.Bus)

	s.Messaging = messaging.NewService(mc, s.Users, s.RBAC, s.Notif)
	s.Announce = announcements.NewService(mc, s.Users, s.Courses, s.Notif)
	s.Ads = ads.NewService(mc)

	s.Finance = finance.NewService(mc, s.Users)
	s.Payroll = payroll.NewService(mc, s.Users, s.Finance)
	s.Payroll.Subscribe(s.Bus)

	s.Reports = reports.NewService(mc, reports.Deps{
		Users: s.Users, Courses: s.Courses, Sessions: s.Sessions, Attendance: s.Attendance,
		Grading: s.Grading, Scoring: s.Scoring, Finance: s.Finance,
	})
	s.Security = security.NewService(mc, s.Auth, s.Users)
	s.AppMeta = appmeta.NewService(s.Settings, s.Cfg.AppVersionLabel)

	s.Sync = datasync.NewService(mc)
	datasync.RegisterDefaults(s.Sync, mc, datasync.ScopeDeps{Authz: s.RBAC, Courses: s.Courses, Users: s.Users})
	s.registerPushHandlers()

	s.Calendar = calendar.NewService(calendar.Sources{
		Users: s.Users, Courses: s.Courses, Sessions: s.Sessions, Exams: s.Exams,
		Assignments: s.Grading, Finance: s.Finance, Holidays: s.Settings,
	})
	s.Overview = overview.NewService(overview.Sources{
		Users: s.Users, Courses: s.Courses, Sessions: s.Sessions, Attendance: s.Attendance,
	})
}
