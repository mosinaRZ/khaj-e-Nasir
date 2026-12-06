package sessions

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/scheduling"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/mongox"
)

// maxGenerate caps how many sessions one generation call may create.
const maxGenerate = 400

// GenerateResult summarises a generation run.
type GenerateResult struct {
	Created        int                   `json:"created"`
	Skipped        int                   `json:"skipped"`
	HolidayFlagged int                   `json:"holidayFlagged"`
	Conflicts      []scheduling.Conflict `json:"conflicts,omitempty"`
}

// plannedSlot is one session about to be created.
type plannedSlot struct {
	start, end time.Time
	holiday    string
}

// Generate creates sessions for every matching weekday of the pattern's date
// range. It is idempotent per (pattern, start time). Room/teacher conflicts
// abort with 409 unless force is true (requires the override permission,
// checked by the handler). Sessions on holidays are only flagged.
func (s *Service) Generate(ctx context.Context, courseID, patternID string, force bool, by string) (*GenerateResult, error) {
	p, err := s.deps.Courses.GetPattern(ctx, patternID)
	if err != nil {
		return nil, err
	}
	if p.CourseID != courseID {
		return nil, apperr.NotFound("pattern")
	}
	slots, err := s.planSlots(ctx, p)
	if err != nil {
		return nil, err
	}
	existing, err := s.existingStarts(ctx, p.ID)
	if err != nil {
		return nil, err
	}
	res := &GenerateResult{}
	fresh := make([]plannedSlot, 0, len(slots))
	for _, sl := range slots {
		if existing[sl.start.Unix()] {
			res.Skipped++
			continue
		}
		fresh = append(fresh, sl)
	}
	if len(fresh) > maxGenerate {
		return nil, apperr.Validation("too many sessions in one request; narrow the date range")
	}
	for _, sl := range fresh {
		got, err := s.deps.Checker.CheckSlot(ctx, scheduling.Slot{CourseID: courseID, RoomID: p.RoomID, TeacherID: p.TeacherID, Start: sl.start, End: sl.end})
		if err != nil {
			return nil, err
		}
		res.Conflicts = append(res.Conflicts, got...)
	}
	if len(res.Conflicts) > 0 && !force {
		return nil, apperr.Conflict("room or teacher conflicts detected").WithCode("schedule_conflict").WithDetails(res.Conflicts)
	}
	next, err := s.nextNumber(ctx, courseID)
	if err != nil {
		return nil, err
	}
	for i, sl := range fresh {
		sess := &domain.Session{CourseID: courseID, PatternID: p.ID, Number: next + i, StartsAt: sl.start, EndsAt: sl.end,
			Mode: p.Mode, RoomID: p.RoomID, TeacherID: p.TeacherID, Status: domain.SessionPlanned, HolidayTitle: sl.holiday}
		sess.CreatedBy = by
		if err := s.store.Insert(ctx, sess); err != nil {
			return nil, err
		}
		res.Created++
		if sl.holiday != "" {
			res.HolidayFlagged++
		}
	}
	s.deps.Bus.Publish(ctx, events.TopicCourseSessions, events.CourseSessionsChanged{CourseID: courseID})
	return res, nil
}

// planSlots expands a pattern into concrete UTC time ranges (Tehran clock).
func (s *Service) planSlots(ctx context.Context, p *domain.SchedulePattern) ([]plannedSlot, error) {
	from, err := timex.ParseDate(p.FromDate)
	if err != nil {
		return nil, apperr.Validation("pattern fromDate is invalid")
	}
	to, err := timex.ParseDate(p.ToDate)
	if err != nil {
		return nil, apperr.Validation("pattern toDate is invalid")
	}
	days := map[time.Weekday]bool{}
	for _, d := range p.Weekdays {
		days[time.Weekday(d)] = true
	}
	var out []plannedSlot
	for d := from; !d.After(to); d = d.AddDate(0, 0, 1) {
		if !days[d.Weekday()] {
			continue
		}
		start, err1 := timex.CombineTehran(d, p.StartClock)
		end, err2 := timex.CombineTehran(d, p.EndClock)
		if err1 != nil || err2 != nil {
			return nil, apperr.Validation("pattern clock is invalid")
		}
		sl := plannedSlot{start: start, end: end}
		if h, err := s.deps.Holidays.HolidayOn(ctx, timex.DateString(d)); err == nil && h != nil {
			sl.holiday = h.Title
		}
		out = append(out, sl)
	}
	return out, nil
}

// existingStarts returns the start instants (unix) of sessions already generated from a pattern.
func (s *Service) existingStarts(ctx context.Context, patternID string) (map[int64]bool, error) {
	list, err := s.store.Find(ctx, bson.M{"patternId": patternID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	m := make(map[int64]bool, len(list))
	for _, x := range list {
		m[x.StartsAt.Unix()] = true
	}
	return m, nil
}

// nextNumber returns the next regular (non-makeup) session number of a course.
func (s *Service) nextNumber(ctx context.Context, courseID string) (int, error) {
	list, err := s.store.Find(ctx, bson.M{"courseId": courseID, "isMakeup": false},
		mongox.FindOpts{Sort: bson.D{{Key: "number", Value: -1}}, Limit: 1})
	if err != nil || len(list) == 0 {
		return 1, err
	}
	return list[0].Number + 1, nil
}

// FutureSlots returns the upcoming busy slots of a course (for student conflict checks).
func (s *Service) FutureSlots(ctx context.Context, courseID string) ([]scheduling.Slot, error) {
	list, err := s.store.Find(ctx, bson.M{"courseId": courseID, "startsAt": bson.M{"$gt": timex.Now()},
		"status": bson.M{"$nin": []string{domain.SessionCancelled, domain.SessionSuspended}}},
		mongox.FindOpts{Sort: bson.D{{Key: "startsAt", Value: 1}}, Limit: 200})
	if err != nil {
		return nil, err
	}
	out := make([]scheduling.Slot, 0, len(list))
	for _, x := range list {
		out = append(out, scheduling.Slot{CourseID: x.CourseID, RoomID: x.RoomID, TeacherID: x.TeacherID, Start: x.StartsAt, End: x.EndsAt})
	}
	return out, nil
}
