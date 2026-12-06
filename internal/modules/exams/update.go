package exams

import (
	"context"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/settings"
	"khajenasir-man/internal/modules/sms"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/logx"
)

// UpdateInput is a partial exam update.
type UpdateInput struct {
	Title           *string
	StartsAt        *time.Time
	DurationMinutes *int
	RoomID          *string
	Topics          *string
	Notes           *string
	Reminders       *[]domain.ReminderRule
	Force           bool
}

// Update edits an exam. A time change reschedules the reminders and sends an
// automatic "rescheduled" notice (in-app + SMS) to students and guardians.
func (s *Service) Update(ctx context.Context, id string, in UpdateInput) (*CreateResult, error) {
	cur, err := s.store.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if cur.Status == StatusCancelled || cur.Status == StatusDone {
		return nil, apperr.Conflict("the exam is " + cur.Status)
	}
	next := *cur
	set := bson.M{}
	if in.Title != nil {
		next.Title = strings.TrimSpace(*in.Title)
		set["title"] = next.Title
	}
	if in.Topics != nil {
		set["topics"] = *in.Topics
	}
	if in.Notes != nil {
		set["notes"] = *in.Notes
	}
	if in.RoomID != nil {
		next.RoomID = *in.RoomID
		set["roomId"] = next.RoomID
	}
	if in.Reminders != nil {
		if err := settings.ValidateReminders(*in.Reminders); err != nil {
			return nil, err
		}
		next.Reminders = *in.Reminders
		set["reminders"] = next.Reminders
	}
	timeChanged := false
	if in.StartsAt != nil || in.DurationMinutes != nil {
		if in.StartsAt != nil {
			next.StartsAt = in.StartsAt.UTC()
		}
		if in.DurationMinutes != nil {
			next.DurationMinutes = *in.DurationMinutes
		}
		if next.DurationMinutes < 10 || next.DurationMinutes > 600 || !next.StartsAt.After(timex.Now()) {
			return nil, apperr.Validation("startsAt must be in the future and durationMinutes between 10 and 600")
		}
		next.EndsAt = next.StartsAt.Add(time.Duration(next.DurationMinutes) * time.Minute)
		timeChanged = !next.StartsAt.Equal(cur.StartsAt) || next.DurationMinutes != cur.DurationMinutes
		set["startsAt"], set["endsAt"], set["durationMinutes"] = next.StartsAt, next.EndsAt, next.DurationMinutes
	}
	if len(set) == 0 {
		return nil, apperr.BadRequest("no fields to update")
	}
	res := &CreateResult{}
	if timeChanged || in.RoomID != nil {
		if err := s.checkConflicts(ctx, cur.CourseID, next.RoomID, next.StartsAt, next.EndsAt, id, in.Force, res); err != nil {
			return nil, err
		}
	}
	if timeChanged {
		set["status"] = StatusRescheduled
	}
	if err := s.store.Update(ctx, id, set); err != nil {
		return nil, err
	}
	updated, err := s.store.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if timeChanged || in.Reminders != nil {
		if err := s.scheduleReminders(ctx, updated); err != nil {
			return nil, err
		}
	}
	if timeChanged {
		s.announce(ctx, updated, sms.TplExamRescheduled, "exam.rescheduled", "زمان آزمون تغییر کرد: ")
	}
	res.Exam = updated
	return res, nil
}

// Cancel cancels an exam, its pending reminders, and notifies everyone.
func (s *Service) Cancel(ctx context.Context, id string) (*domain.ExamEvent, error) {
	cur, err := s.store.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if cur.Status == StatusCancelled || cur.Status == StatusDone {
		return nil, apperr.Conflict("the exam is already " + cur.Status)
	}
	if err := s.store.Update(ctx, id, bson.M{"status": StatusCancelled}); err != nil {
		return nil, err
	}
	if _, err := s.deps.Scheduler.CancelPrefix(ctx, keyPrefix(id)); err != nil {
		return nil, err
	}
	cur.Status = StatusCancelled
	s.announce(ctx, cur, sms.TplExamCancelled, "exam.cancelled", "آزمون لغو شد: ")
	return cur, nil
}

// MarkDone flags an exam as finished (after it took place).
func (s *Service) MarkDone(ctx context.Context, id string) error {
	return s.store.Update(ctx, id, bson.M{"status": StatusDone})
}

// announce sends the automatic in-app + SMS notice of a change to an exam.
func (s *Service) announce(ctx context.Context, e *domain.ExamEvent, tpl, noticeType, titlePrefix string) {
	course, err := s.deps.Courses.Get(ctx, e.CourseID)
	if err != nil {
		return
	}
	members, _ := s.deps.Courses.MemberIDs(ctx, e.CourseID)
	params := examParams(e, course.Name)
	logx.IfErr(s.deps.Notifier.Notify(ctx, s.withGuardians(ctx, members), notifications.Notice{Type: noticeType, Title: titlePrefix + e.Title,
		Body: course.Name, Data: map[string]any{"examId": e.ID, "courseId": e.CourseID}}), "exam notification failed")
	key := noticeType + ":" + e.ID + ":" + params["date"] + params["time"]
	logx.IfErr(s.sendSMS(ctx, members, "both", tpl, params, key), "exam notification failed")
}
