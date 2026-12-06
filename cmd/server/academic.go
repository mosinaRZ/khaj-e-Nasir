package main

import (
	"khajenasir-man/internal/modules/attendance"
	"khajenasir-man/internal/modules/courses"
	"khajenasir-man/internal/modules/exams"
	"khajenasir-man/internal/modules/grading"
	"khajenasir-man/internal/modules/scoring"
	"khajenasir-man/internal/modules/sessions"
)

// buildAcademic constructs courses, sessions, attendance, scoring, grading
// and exams, wiring the cross-module interfaces that cannot be passed to
// constructors without import cycles.
func (s *Services) buildAcademic() {
	mc := s.Mongo
	s.Courses = courses.NewService(mc, s.Users, s.RBAC, s.Checker)
	s.RBAC.SetMembership(s.Courses)
	s.SMS.SetCourseMembers(s.Courses)

	s.Sessions = sessions.NewService(mc, sessions.Deps{
		Courses: s.Courses, Holidays: s.Settings, Guardians: s.Users, SMS: s.SMS,
		Notifier: s.Notif, Checker: s.Checker, Bus: s.Bus,
	})
	s.Courses.SetSlotLister(s.Sessions)

	s.Attendance = attendance.NewService(mc, attendance.Deps{
		Sessions: s.Sessions, Courses: s.Courses, Settings: s.Settings, Directory: s.Users,
		SMS: s.SMS, Notifier: s.Notif, Guardians: s.Users, Bus: s.Bus,
	})

	s.Scoring = scoring.NewService(mc, s.Users, s.Settings)
	s.Scoring.Subscribe(s.Bus)

	s.Grading = grading.NewService(mc, grading.Deps{Courses: s.Courses, Guardians: s.Users, Notifier: s.Notif, Bus: s.Bus})

	s.Exams = exams.NewService(mc, exams.Deps{
		Courses: s.Courses, Settings: s.Settings, Scheduler: s.Jobs, Directory: s.Users,
		SMS: s.SMS, Notifier: s.Notif, Checker: s.Checker,
	})
}
