package exams

import (
	"context"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/scheduling"
	"khajenasir-man/internal/modules/settings"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/logx"
	"khajenasir-man/internal/platform/mongox"
)

// Exam statuses.
const (
	StatusScheduled   = "scheduled"
	StatusRescheduled = "rescheduled"
	StatusCancelled   = "cancelled"
	StatusDone        = "done"
)

// ExamInput is the payload to create an exam.
type ExamInput struct {
	Title           string                `json:"title"`
	StartsAt        time.Time             `json:"startsAt"`
	DurationMinutes int                   `json:"durationMinutes"`
	RoomID          string                `json:"roomId"`
	Topics          string                `json:"topics"`
	Notes           string                `json:"notes"`
	Reminders       []domain.ReminderRule `json:"reminders"`
	Force           bool                  `json:"force"`
}

// CreateResult is returned when an exam is created.
type CreateResult struct {
	Exam         *domain.ExamEvent     `json:"exam"`
	Warnings     []string              `json:"warnings,omitempty"`
	Conflicts    []scheduling.Conflict `json:"studentConflicts,omitempty"`
	EstimatedSMS int                   `json:"estimatedSms"`
}

// validate normalises and checks the common exam fields.
func (in *ExamInput) validate() error {
	in.Title = strings.TrimSpace(in.Title)
	if in.Title == "" || in.DurationMinutes < 10 || in.DurationMinutes > 600 {
		return apperr.Validation("title is required and durationMinutes must be between 10 and 600")
	}
	if !in.StartsAt.After(timex.Now()) {
		return apperr.Validation("startsAt must be in the future")
	}
	return nil
}

// Create schedules an in-person exam, its reminders and the first notice.
func (s *Service) Create(ctx context.Context, courseID string, in ExamInput, by string) (*CreateResult, error) {
	if err := in.validate(); err != nil {
		return nil, err
	}
	course, err := s.deps.Courses.Get(ctx, courseID)
	if err != nil {
		return nil, err
	}
	app, err := s.deps.Settings.App(ctx)
	if err != nil {
		return nil, err
	}
	rules := in.Reminders
	if rules == nil {
		rules = app.ExamReminderDefaults
	}
	if err := settings.ValidateReminders(rules); err != nil {
		return nil, err
	}
	start := in.StartsAt.UTC()
	end := start.Add(time.Duration(in.DurationMinutes) * time.Minute)
	res := &CreateResult{}
	if err := s.checkConflicts(ctx, courseID, in.RoomID, start, end, "", in.Force, res); err != nil {
		return nil, err
	}
	e := &domain.ExamEvent{CourseID: courseID, Title: in.Title, StartsAt: start, EndsAt: end, DurationMinutes: in.DurationMinutes,
		RoomID: in.RoomID, Topics: in.Topics, Notes: in.Notes, Kind: "inperson", Status: StatusScheduled, Reminders: rules}
	e.CreatedBy = by
	if err := s.store.Insert(ctx, e); err != nil {
		return nil, err
	}
	if err := s.scheduleReminders(ctx, e); err != nil {
		return nil, err
	}
	members, _ := s.deps.Courses.MemberIDs(ctx, courseID)
	logx.IfErr(s.deps.Notifier.Notify(ctx, s.withGuardians(ctx, members), notifications.Notice{Type: "exam.created",
		Title: "آزمون جدید: " + e.Title, Body: course.Name, Data: map[string]any{"examId": e.ID, "courseId": courseID}}), "exam notification failed")
	res.Exam = e
	res.EstimatedSMS = s.estimateSMS(ctx, members, rules)
	return res, nil
}

// checkConflicts blocks on room conflicts (unless forced) and collects
// non-blocking warnings: holiday and student overlaps.
func (s *Service) checkConflicts(ctx context.Context, courseID, roomID string, start, end time.Time, excludeExam string, force bool, res *CreateResult) error {
	got, err := s.deps.Checker.CheckSlot(ctx, scheduling.Slot{CourseID: courseID, RoomID: roomID, Start: start, End: end, ExcludeExamID: excludeExam})
	if err != nil {
		return err
	}
	if len(got) > 0 && !force {
		return apperr.Conflict("room conflict").WithCode("schedule_conflict").WithDetails(got)
	}
	if h, err := s.deps.Settings.HolidayOn(ctx, timex.DateString(timex.TehranDate(start))); err == nil && h != nil {
		res.Warnings = append(res.Warnings, "the exam date is a holiday: "+h.Title)
	}
	members, _ := s.deps.Courses.MemberIDs(ctx, courseID)
	conflicts, err := s.deps.Checker.StudentExamConflicts(ctx, courseID, start, end, members)
	if err != nil {
		return err
	}
	res.Conflicts = conflicts
	return nil
}

// withGuardians appends the guardians of the students to the recipient list.
func (s *Service) withGuardians(ctx context.Context, studentIDs []string) []string {
	out := append([]string(nil), studentIDs...)
	for _, id := range studentIDs {
		if gs, err := s.deps.Directory.GuardiansOf(ctx, id); err == nil {
			out = append(out, gs...)
		}
	}
	return out
}

// ListByCourse returns a course's exams ordered by date.
func (s *Service) ListByCourse(ctx context.Context, courseID string, upcomingOnly bool) ([]domain.ExamEvent, error) {
	q := bson.M{"courseId": courseID}
	if upcomingOnly {
		q["startsAt"] = bson.M{"$gte": timex.Now()}
		q["status"] = bson.M{"$ne": StatusCancelled}
	}
	return s.store.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "startsAt", Value: 1}}, Limit: 500})
}

// Between returns non-cancelled exams of the given courses within [from, to).
func (s *Service) Between(ctx context.Context, courseIDs []string, from, to time.Time) ([]domain.ExamEvent, error) {
	if len(courseIDs) == 0 {
		return []domain.ExamEvent{}, nil
	}
	return s.store.Find(ctx, bson.M{"courseId": bson.M{"$in": courseIDs}, "status": bson.M{"$ne": StatusCancelled},
		"startsAt": bson.M{"$gte": from, "$lt": to}}, mongox.FindOpts{Sort: bson.D{{Key: "startsAt", Value: 1}}, Limit: 1000})
}
