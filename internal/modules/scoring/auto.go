package scoring

import (
	"context"
	"fmt"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/mongox"
)

// Subscribe registers the event handlers that produce automatic points.
func (s *Service) Subscribe(bus *events.Bus) {
	bus.Subscribe(events.TopicAttendanceRecorded, func(ctx context.Context, p any) error {
		if e, ok := p.(events.AttendanceRecorded); ok {
			return s.onAttendance(ctx, e)
		}
		return nil
	})
	bus.Subscribe(events.TopicGradeRecorded, func(ctx context.Context, p any) error {
		if e, ok := p.(events.GradeRecorded); ok {
			return s.onGrade(ctx, e)
		}
		return nil
	})
}

// onAttendance awards (or corrects) the points of one attendance record.
func (s *Service) onAttendance(ctx context.Context, e events.AttendanceRecorded) error {
	rule := domain.RulePresent
	switch e.Status {
	case domain.AttLate:
		rule = domain.RuleLate
	case domain.AttAbsent:
		rule = domain.RuleAbsent
		if e.Excused {
			rule = domain.RuleAbsentExcused
		}
	}
	scope := fmt.Sprintf("att:%s:%s", e.SessionID, e.StudentID)
	if err := s.applyAuto(ctx, scope, e.StudentID, e.CourseID, e.SessionID, rule, e.SessionStart); err != nil {
		return err
	}
	if e.Status != domain.AttPresent {
		return nil
	}
	if err := s.checkStreak(ctx, e); err != nil {
		return err
	}
	return s.checkFullWeek(ctx, e)
}

// onGrade awards points for delivered / missing assignments.
func (s *Service) onGrade(ctx context.Context, e events.GradeRecorded) error {
	if e.Delivered == nil {
		return nil
	}
	rule := domain.RuleAssignmentMiss
	if *e.Delivered {
		rule = domain.RuleAssignmentDone
	}
	return s.applyAuto(ctx, "grade:"+e.GradeID, e.StudentID, e.CourseID, "", rule, timex.Now())
}

// applyAuto reverses the active automatic entries of a scope (keyed by
// refKey prefix) and appends a fresh entry for the given rule. Entries are
// never edited, so corrections stay visible in the ledger.
func (s *Service) applyAuto(ctx context.Context, scope, studentID, courseID, sessionID, rule string, at time.Time) error {
	prefix := scope + ":"
	all, err := s.entries.Find(ctx, bson.M{"refKey": bson.M{"$regex": "^" + regexpQuote(prefix)}}, mongox.FindOpts{})
	if err != nil {
		return err
	}
	reversed := map[string]bool{}
	for _, x := range all {
		if x.ReversalOf != "" {
			reversed[x.ReversalOf] = true
		}
	}
	count := 0
	for _, x := range all {
		if x.ReversalOf != "" {
			continue
		}
		count++
		if !reversed[x.ID] {
			if _, err := s.Reverse(ctx, x.ID, "automatic correction", "system"); err != nil {
				return err
			}
		}
	}
	pts, ok := s.rulePoints(ctx, rule)
	if !ok || pts == 0 {
		return nil
	}
	mult, evID := s.multiplierFor(ctx, pts, courseID, at)
	e := &domain.ScoreEntry{StudentID: studentID, Points: applyMultiplier(pts, mult), Source: domain.ScoreAuto, RuleKey: rule,
		CourseID: courseID, SessionID: sessionID, RefKey: fmt.Sprintf("%s%d", prefix, count+1), Multiplier: mult, EventID: evID}
	e.CreatedBy = "system"
	return s.entries.Insert(ctx, e)
}

// regexpQuote escapes regex metacharacters in a literal prefix.
func regexpQuote(s string) string {
	var b strings.Builder
	for _, r := range s {
		if strings.ContainsRune(`\.+*?()|[]{}^$`, r) {
			b.WriteRune('\\')
		}
		b.WriteRune(r)
	}
	return b.String()
}
