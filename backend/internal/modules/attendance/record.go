package attendance

import (
	"context"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/events"
)

// maxDelayMinutes bounds the delay a teacher can enter.
const maxDelayMinutes = 300

// EntryInput is one student's attendance entered by the teacher or monitor.
type EntryInput struct {
	StudentID    string `json:"studentId"`
	Absent       bool   `json:"absent"`
	DelayMinutes int    `json:"delayMinutes"`
	Reason       string `json:"reason"`
}

// RecordInput is a bulk attendance submission for one session. ClientTime and
// IdempotencyKey make offline-queued retries safe.
type RecordInput struct {
	Entries        []EntryInput `json:"entries"`
	ClientTime     time.Time    `json:"clientTime"`
	IdempotencyKey string       `json:"idempotencyKey"`
}

// RecordResult summarises a submission. Stale counts entries that were not
// applied because a newer edit of the same student already exists (see
// isStale).
type RecordResult struct {
	Created   int `json:"created"`
	Updated   int `json:"updated"`
	Unchanged int `json:"unchanged"`
	Stale     int `json:"stale"`
}

// Change is one record that was created or modified (for auditing).
type Change struct {
	Before *domain.Attendance
	After  *domain.Attendance
}

// clockSkewAllowance bounds how far in the future a client clock may be before
// its timestamp is ignored.
const clockSkewAllowance = 5 * time.Minute

// editTime is the moment an incoming edit was made: the client's own clock
// when it is plausible (offline queues), otherwise the server's receive time.
func editTime(clientTime, now time.Time) time.Time {
	if clientTime.IsZero() || clientTime.After(now.Add(clockSkewAllowance)) {
		return now
	}
	return clientTime.UTC()
}

// storedTime is the moment a stored record was last edited.
func storedTime(a *domain.Attendance) time.Time {
	if !a.ClientTime.IsZero() {
		return a.ClientTime
	}
	return a.RecordedAt
}

// isStale reports whether an incoming edit is older than the stored record.
// Without this rule an old offline queue, flushed after another teacher has
// corrected the attendance online, would silently overwrite the newer edit.
func isStale(cur *domain.Attendance, incoming time.Time) bool {
	return incoming.Before(storedTime(cur))
}

// Record stores attendance for a session. All entries are written in one
// transaction (either every entry is applied or none), changes after the edit
// window require canEditLate, and an entry older than the stored record is
// skipped instead of overwriting it. Notifications and events are emitted only
// after the commit. It returns the changes so the caller can audit them.
func (s *Service) Record(ctx context.Context, sessionID string, in RecordInput, actor string, canEditLate bool) (*RecordResult, []Change, error) {
	sess, err := s.deps.Sessions.Get(ctx, sessionID)
	if err != nil {
		return nil, nil, err
	}
	app, err := s.deps.Settings.App(ctx)
	if err != nil {
		return nil, nil, err
	}
	if err := s.checkWindow(sess, app, canEditLate); err != nil {
		return nil, nil, err
	}
	var res *RecordResult
	var changes []Change
	err = s.client.WithTx(ctx, func(ctx context.Context) error {
		// the transaction function may run more than once: start from scratch
		res, changes = &RecordResult{}, nil
		for _, e := range in.Entries {
			ch, stale, err := s.recordOne(ctx, sess, e, in, app.LateGraceMinutes, actor)
			if err != nil {
				return err
			}
			switch {
			case stale:
				res.Stale++
			case ch == nil:
				res.Unchanged++
			case ch.Before == nil:
				res.Created++
				changes = append(changes, *ch)
			default:
				res.Updated++
				changes = append(changes, *ch)
			}
		}
		return nil
	})
	if err != nil {
		return nil, nil, err
	}
	for _, ch := range changes {
		prev := ""
		if ch.Before != nil {
			prev = ch.Before.Status
		}
		s.afterChange(ctx, sess, ch.After, prev, actor)
	}
	return res, changes, nil
}

// checkWindow validates session status and the allowed time window.
func (s *Service) checkWindow(sess *domain.Session, app domain.AppSettings, canEditLate bool) error {
	switch sess.Status {
	case domain.SessionCancelled, domain.SessionSuspended, domain.SessionNotHeld:
		return apperr.Conflict("attendance cannot be recorded for a " + sess.Status + " session")
	}
	now := timex.Now()
	if now.Before(sess.StartsAt.Add(-30 * time.Minute)) {
		return apperr.Validation("attendance can be recorded from 30 minutes before the session starts")
	}
	if now.After(sess.StartsAt.Add(time.Duration(app.AttendanceEditHours)*time.Hour)) && !canEditLate {
		return apperr.Forbidden("the attendance edit window has closed").WithCode("edit_window_closed")
	}
	return nil
}

// recordOne upserts one student's record. It returns a nil change when nothing
// changed and stale=true when a newer edit already exists. It only writes to
// the database; afterChange is called by Record once the transaction commits.
func (s *Service) recordOne(ctx context.Context, sess *domain.Session, e EntryInput, in RecordInput, grace int, actor string) (*Change, bool, error) {
	if e.DelayMinutes < 0 || e.DelayMinutes > maxDelayMinutes {
		return nil, false, apperr.Validation("delayMinutes must be between 0 and 300")
	}
	if !s.deps.Courses.IsMember(ctx, sess.CourseID, e.StudentID) {
		return nil, false, apperr.Validation("student " + e.StudentID + " is not a member of this course")
	}
	status := StatusFor(e.Absent, e.DelayMinutes, grace)
	excused := false
	if status == domain.AttAbsent {
		var err error
		if excused, err = s.notices.Exists(ctx, bson.M{"sessionId": sess.ID, "studentId": e.StudentID}); err != nil {
			return nil, false, err
		}
	}
	cur, err := s.records.FindOneOrNil(ctx, bson.M{"sessionId": sess.ID, "studentId": e.StudentID})
	if err != nil {
		return nil, false, err
	}
	now := timex.Now()
	at := editTime(in.ClientTime, now)
	next := &domain.Attendance{SessionID: sess.ID, CourseID: sess.CourseID, StudentID: e.StudentID, Status: status,
		DelayMinutes: e.DelayMinutes, Reason: strings.TrimSpace(e.Reason), Excused: excused, RecordedBy: actor,
		RecordedAt: now, ClientTime: at, IdempotencyKey: in.IdempotencyKey}
	if cur == nil {
		if err := s.records.Insert(ctx, next); err != nil {
			return nil, false, err
		}
		return &Change{After: next}, false, nil
	}
	if in.IdempotencyKey != "" && cur.IdempotencyKey == in.IdempotencyKey {
		return nil, false, nil
	}
	if isStale(cur, at) {
		return nil, true, nil
	}
	if cur.Status == status && cur.DelayMinutes == e.DelayMinutes && cur.Reason == next.Reason {
		return nil, false, nil
	}
	before := *cur
	set := bson.M{"status": status, "delayMinutes": e.DelayMinutes, "reason": next.Reason, "excused": excused,
		"recordedBy": actor, "recordedAt": now, "clientTime": at, "idempotencyKey": in.IdempotencyKey}
	if err := s.records.Update(ctx, cur.ID, set); err != nil {
		return nil, false, err
	}
	updated, err := s.records.Get(ctx, cur.ID)
	if err != nil {
		return nil, false, err
	}
	return &Change{Before: &before, After: updated}, false, nil
}

// afterChange publishes the event and sends notifications for a changed record.
func (s *Service) afterChange(ctx context.Context, sess *domain.Session, a *domain.Attendance, prev, actor string) {
	s.deps.Bus.Publish(ctx, events.TopicAttendanceRecorded, events.AttendanceRecorded{SessionID: sess.ID, CourseID: sess.CourseID,
		StudentID: a.StudentID, Status: a.Status, PrevStatus: prev, DelayMinutes: a.DelayMinutes, Excused: a.Excused,
		SessionStart: sess.StartsAt, Actor: actor})
	if a.Status != prev && (a.Status == domain.AttAbsent || a.Status == domain.AttLate) {
		s.notifyGuardians(ctx, sess, a)
	}
}
