package attendance

import (
	"context"
	"fmt"
	"log/slog"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/sms"
	"khajenasir-man/internal/pkg/jalali"
	"khajenasir-man/internal/pkg/persian"
	"khajenasir-man/internal/platform/logx"
)

// notifyGuardians sends the automatic absence/lateness SMS to the student and
// the guardians (the same status is never sent twice for a session+student)
// plus an in-app notice.
func (s *Service) notifyGuardians(ctx context.Context, sess *domain.Session, a *domain.Attendance) {
	course, err := s.deps.Courses.Get(ctx, sess.CourseID)
	if err != nil {
		slog.Error("attendance: notify: course lookup failed", "err", err)
		return
	}
	names, _ := s.deps.Directory.DisplayNames(ctx, []string{a.StudentID})
	params := map[string]string{
		"student": names[a.StudentID], "session": persian.Digits(fmt.Sprint(sess.Number)), "course": course.Name,
		"date": persian.Digits(jalali.FromTime(sess.StartsAt).String()), "minutes": persian.Digits(fmt.Sprint(a.DelayMinutes)),
	}
	tpl := sms.TplAttendanceAbsent
	title := "غیبت در جلسه"
	if a.Status == domain.AttLate {
		tpl, title = sms.TplAttendanceLate, "تاخیر در جلسه"
	}
	key := fmt.Sprintf("att:%s:%s:%s", sess.ID, a.StudentID, a.Status)
	if _, err := s.deps.SMS.EnqueueToUsers(ctx, []string{a.StudentID}, true, sms.Request{TemplateKey: tpl, Params: params, DedupeKey: key}); err != nil {
		slog.Error("attendance: notify: sms enqueue failed", "err", err)
	}
	recipients := []string{a.StudentID}
	if gs, err := s.deps.Guardians.GuardiansOf(ctx, a.StudentID); err == nil {
		recipients = append(recipients, gs...)
	}
	logx.IfErr(s.deps.Notifier.Notify(ctx, recipients, notifications.Notice{Type: "attendance." + a.Status, Title: title,
		Body: names[a.StudentID] + " - " + course.Name, Data: map[string]any{"sessionId": sess.ID, "studentId": a.StudentID}}), "attendance notification failed")
}
