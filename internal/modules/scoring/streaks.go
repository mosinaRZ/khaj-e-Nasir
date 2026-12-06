package scoring

import (
	"context"
	"fmt"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/mongox"
)

// checkStreak awards the streak bonus when the student's current run of
// consecutive on-time (present) held sessions reaches a multiple of five.
func (s *Service) checkStreak(ctx context.Context, e events.AttendanceRecorded) error {
	held, err := s.sessions.Find(ctx, bson.M{"courseId": e.CourseID, "status": domain.SessionHeld, "startsAt": bson.M{"$lte": e.SessionStart}},
		mongox.FindOpts{Sort: bson.D{{Key: "startsAt", Value: -1}}, Limit: 60})
	if err != nil {
		return err
	}
	length := 0
	for _, sess := range held {
		ok, err := s.attend.Exists(ctx, bson.M{"sessionId": sess.ID, "studentId": e.StudentID, "status": domain.AttPresent})
		if err != nil {
			return err
		}
		if !ok {
			break
		}
		length++
	}
	if length == 0 || length%5 != 0 {
		return nil
	}
	return s.awardOnce(ctx, fmt.Sprintf("streak5:%s:%s:%s", e.CourseID, e.StudentID, e.SessionID), e, domain.RuleStreak5)
}

// weekStartTehran returns the UTC instant of Saturday 00:00 (Tehran) of the
// Persian week that contains t.
func weekStartTehran(t time.Time) time.Time {
	l := t.In(timex.Tehran)
	offset := (int(l.Weekday()) + 1) % 7
	d := time.Date(l.Year(), l.Month(), l.Day()-offset, 0, 0, 0, 0, timex.Tehran)
	return d.UTC()
}

// checkFullWeek awards the weekly bonus when every held session of the
// course in this Persian week was attended on time and no session of the
// week is still pending.
func (s *Service) checkFullWeek(ctx context.Context, e events.AttendanceRecorded) error {
	start := weekStartTehran(e.SessionStart)
	end := start.AddDate(0, 0, 7)
	week, err := s.sessions.Find(ctx, bson.M{"courseId": e.CourseID, "isMakeup": false, "startsAt": bson.M{"$gte": start, "$lt": end}}, mongox.FindOpts{})
	if err != nil {
		return err
	}
	heldCount := 0
	for _, sess := range week {
		switch sess.Status {
		case domain.SessionHeld:
			heldCount++
			ok, err := s.attend.Exists(ctx, bson.M{"sessionId": sess.ID, "studentId": e.StudentID, "status": domain.AttPresent})
			if err != nil || !ok {
				return err
			}
		case domain.SessionPlanned, domain.SessionInProgress:
			return nil
		}
	}
	if heldCount < 2 {
		return nil
	}
	return s.awardOnce(ctx, fmt.Sprintf("week:%s:%s:%d", e.CourseID, e.StudentID, start.Unix()), e, domain.RuleFullWeek)
}

// awardOnce inserts a bonus entry identified by a unique refKey (idempotent).
func (s *Service) awardOnce(ctx context.Context, refKey string, e events.AttendanceRecorded, rule string) error {
	pts, ok := s.rulePoints(ctx, rule)
	if !ok || pts == 0 {
		return nil
	}
	mult, evID := s.multiplierFor(ctx, pts, e.CourseID, e.SessionStart)
	entry := &domain.ScoreEntry{StudentID: e.StudentID, Points: applyMultiplier(pts, mult), Source: domain.ScoreAuto, RuleKey: rule,
		CourseID: e.CourseID, SessionID: e.SessionID, RefKey: refKey, Multiplier: mult, EventID: evID}
	entry.CreatedBy = "system"
	err := s.entries.Insert(ctx, entry)
	if err != nil && isDuplicate(err) {
		return nil
	}
	return err
}
