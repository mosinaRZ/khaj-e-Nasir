package sessions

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

// notifyMembers informs students and guardians of a suspended/cancelled
// session: always in-app, and by SMS only when notify is true.
func (s *Service) notifyMembers(ctx context.Context, sess *domain.Session, status, reason string, notify bool) {
	course, err := s.deps.Courses.Get(ctx, sess.CourseID)
	if err != nil {
		slog.Error("sessions: notify: course lookup failed", "err", err)
		return
	}
	members, err := s.deps.Courses.MemberIDs(ctx, sess.CourseID)
	if err != nil {
		slog.Error("sessions: notify: members lookup failed", "err", err)
		return
	}
	recipients := append([]string(nil), members...)
	for _, m := range members {
		if gs, err := s.deps.Guardians.GuardiansOf(ctx, m); err == nil {
			recipients = append(recipients, gs...)
		}
	}
	word, tpl := "تعلیق", sms.TplSessionSuspended
	if status == domain.SessionCancelled {
		word, tpl = "لغو", sms.TplSessionCancelled
	}
	date := persian.Digits(jalali.FromTime(sess.StartsAt).String())
	title := fmt.Sprintf("جلسه %s دوره %s %s شد", persian.Digits(fmt.Sprint(sess.Number)), course.Name, word)
	logx.IfErr(s.deps.Notifier.Notify(ctx, recipients, notifications.Notice{Type: "session." + status, Title: title, Body: reason,
		Data: map[string]any{"sessionId": sess.ID, "courseId": sess.CourseID}}), "session notification failed")
	if !notify {
		return
	}
	params := map[string]string{"session": persian.Digits(fmt.Sprint(sess.Number)), "course": course.Name, "date": date, "reason": reason}
	_, err = s.deps.SMS.EnqueueToUsers(ctx, members, true, sms.Request{TemplateKey: tpl, Params: params, DedupeKey: "session:" + sess.ID + ":" + status})
	if err != nil {
		slog.Error("sessions: notify: sms enqueue failed", "err", err)
	}
}
