package exams

import (
	"context"
	"fmt"
	"log/slog"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/sms"
	"khajenasir-man/internal/pkg/jalali"
	"khajenasir-man/internal/pkg/persian"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/logx"
)

// keyPrefix is the job-key prefix of all reminders of an exam.
func keyPrefix(examID string) string { return "exam:" + examID + ":" }

// scheduleReminders (re)creates one persistent job per reminder rule whose
// time is still in the future. Existing pending reminders are cancelled first.
func (s *Service) scheduleReminders(ctx context.Context, e *domain.ExamEvent) error {
	if _, err := s.deps.Scheduler.CancelPrefix(ctx, keyPrefix(e.ID)); err != nil {
		return err
	}
	now := timex.Now()
	for i, rule := range e.Reminders {
		runAt := e.StartsAt.Add(-time.Duration(rule.OffsetMinutes) * time.Minute)
		if !runAt.After(now) {
			continue // too late to send this reminder; never send reminders late
		}
		payload := map[string]any{"examId": e.ID, "index": i, "startsAt": e.StartsAt.Unix()}
		if err := s.deps.Scheduler.Schedule(ctx, jobKind, fmt.Sprintf("%sr%d:%d", keyPrefix(e.ID), i, e.StartsAt.Unix()), runAt, payload); err != nil {
			return err
		}
	}
	return nil
}

// runReminder is the job handler: it sends one reminder if the exam is
// still scheduled at the same time the job was created for.
func (s *Service) runReminder(ctx context.Context, job domain.ScheduledJob) error {
	examID, _ := job.Payload["examId"].(string)
	e, err := s.store.Get(ctx, examID)
	if err != nil {
		return nil // exam deleted: nothing to do
	}
	idx := toInt(job.Payload["index"])
	if e.Status == StatusCancelled || e.Status == StatusDone || toInt64(job.Payload["startsAt"]) != e.StartsAt.Unix() || idx >= len(e.Reminders) {
		return nil
	}
	rule := e.Reminders[idx]
	course, err := s.deps.Courses.Get(ctx, e.CourseID)
	if err != nil {
		return err
	}
	members, err := s.deps.Courses.MemberIDs(ctx, e.CourseID)
	if err != nil {
		return err
	}
	params := examParams(e, course.Name)
	for _, ch := range rule.Channels {
		switch ch {
		case "app":
			logx.IfErr(s.deps.Notifier.Notify(ctx, s.audience(ctx, members, rule.Recipients), notifications.Notice{Type: "exam.reminder",
				Title: "یادآوری آزمون: " + e.Title, Body: course.Name + " - " + params["date"] + " " + params["time"],
				Data: map[string]any{"examId": e.ID, "courseId": e.CourseID}}), "exam reminder notification failed")
		case "sms":
			key := fmt.Sprintf("exam:%s:%d:r%d", e.ID, e.StartsAt.Unix(), idx)
			if err := s.sendSMS(ctx, members, rule.Recipients, sms.TplExamReminder, params, key); err != nil {
				slog.Error("exams: reminder sms failed", "exam", e.ID, "err", err)
				return err
			}
		}
	}
	return nil
}

// audience returns the user IDs addressed by a recipients rule.
func (s *Service) audience(ctx context.Context, students []string, recipients string) []string {
	switch recipients {
	case "students":
		return students
	case "guardians":
		var out []string
		for _, id := range students {
			if gs, err := s.deps.Directory.GuardiansOf(ctx, id); err == nil {
				out = append(out, gs...)
			}
		}
		return out
	}
	return s.withGuardians(ctx, students)
}

// sendSMS queues a templated SMS for the audience (phones are de-duplicated).
func (s *Service) sendSMS(ctx context.Context, students []string, recipients, tpl string, params map[string]string, dedupe string) error {
	req := sms.Request{TemplateKey: tpl, Params: params, DedupeKey: dedupe}
	switch recipients {
	case "students":
		_, err := s.deps.SMS.EnqueueToUsers(ctx, students, false, req)
		return err
	case "guardians":
		_, err := s.deps.SMS.EnqueueToUsers(ctx, s.audience(ctx, students, "guardians"), false, req)
		return err
	}
	_, err := s.deps.SMS.EnqueueToUsers(ctx, students, true, req)
	return err
}

// examParams builds the template parameters of an exam message.
func examParams(e *domain.ExamEvent, courseName string) map[string]string {
	return map[string]string{
		"exam": e.Title, "course": courseName,
		"date": persian.Digits(jalali.FromTime(e.StartsAt).String()),
		"time": persian.Digits(e.StartsAt.In(timex.Tehran).Format("15:04")),
	}
}

// estimateSMS predicts how many SMS the reminder rules will send.
func (s *Service) estimateSMS(ctx context.Context, students []string, rules []domain.ReminderRule) int {
	total := 0
	for _, r := range rules {
		hasSMS := false
		for _, ch := range r.Channels {
			hasSMS = hasSMS || ch == "sms"
		}
		if !hasSMS {
			continue
		}
		var phones []string
		switch r.Recipients {
		case "students":
			phones, _ = s.deps.Directory.PhonesFor(ctx, students, false)
		case "guardians":
			phones, _ = s.deps.Directory.PhonesFor(ctx, s.audience(ctx, students, "guardians"), false)
		default:
			phones, _ = s.deps.Directory.PhonesFor(ctx, students, true)
		}
		total += len(phones)
	}
	return total
}

// Estimate returns the SMS count for a course and a set of rules (defaults when nil).
func (s *Service) Estimate(ctx context.Context, courseID string, rules []domain.ReminderRule) (int, error) {
	if rules == nil {
		app, err := s.deps.Settings.App(ctx)
		if err != nil {
			return 0, err
		}
		rules = app.ExamReminderDefaults
	}
	members, err := s.deps.Courses.MemberIDs(ctx, courseID)
	if err != nil {
		return 0, err
	}
	return s.estimateSMS(ctx, members, rules), nil
}

// toInt converts a JSON/BSON number (int32, int64, float64) to int.
func toInt(v any) int { return int(toInt64(v)) }

// toInt64 converts a JSON/BSON number to int64.
func toInt64(v any) int64 {
	switch n := v.(type) {
	case int:
		return int64(n)
	case int32:
		return int64(n)
	case int64:
		return n
	case float64:
		return int64(n)
	}
	return 0
}
