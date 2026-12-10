package sessions

import (
	"context"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/scheduling"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/events"
)

// transitions is the session status state machine.
var transitions = map[string][]string{
	domain.SessionPlanned:    {domain.SessionInProgress, domain.SessionHeld, domain.SessionSuspended, domain.SessionCancelled, domain.SessionNotHeld},
	domain.SessionInProgress: {domain.SessionHeld, domain.SessionNotHeld, domain.SessionCancelled},
	domain.SessionSuspended:  {domain.SessionPlanned, domain.SessionCancelled},
}

// canMove reports whether the state machine allows from -> to.
func canMove(from, to string) bool {
	for _, t := range transitions[from] {
		if t == to {
			return true
		}
	}
	return false
}

// TransitionInput carries the details of a status change.
type TransitionInput struct {
	To     string
	Reason string
	Fault  string // teacher | institute (only for not_held)
	Notify bool   // also send SMS to students and guardians
}

// Transition moves a session to a new status, enforcing the state machine.
func (s *Service) Transition(ctx context.Context, id string, in TransitionInput) (*domain.Session, error) {
	sess, err := s.store.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if !canMove(sess.Status, in.To) {
		return nil, apperr.Conflict("cannot change status from " + sess.Status + " to " + in.To).WithCode("invalid_transition")
	}
	set := bson.M{"status": in.To, "statusReason": strings.TrimSpace(in.Reason)}
	if in.To == domain.SessionNotHeld {
		if in.Fault != domain.FaultTeacher && in.Fault != domain.FaultInstitute {
			return nil, apperr.Validation("fault must be teacher or institute for a not-held session")
		}
		set["fault"] = in.Fault
	}
	if in.To == domain.SessionHeld {
		set["heldAt"] = timex.Now()
	}
	if err := s.store.Update(ctx, id, set); err != nil {
		return nil, err
	}
	old := sess.Status
	sess, err = s.store.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	s.deps.Bus.Publish(ctx, events.TopicSessionChanged, events.SessionChanged{SessionID: id, CourseID: sess.CourseID,
		OldStatus: old, NewStatus: in.To, Reason: in.Reason, Notify: in.Notify})
	s.deps.Bus.Publish(ctx, events.TopicCourseSessions, events.CourseSessionsChanged{CourseID: sess.CourseID})
	if in.To == domain.SessionSuspended || in.To == domain.SessionCancelled {
		s.notifyMembers(ctx, sess, in.To, in.Reason, in.Notify)
	}
	return sess, nil
}

// UpdateInput is a partial update of a session's time, room, mode or teacher.
type UpdateInput struct {
	StartsAt  *time.Time
	EndsAt    *time.Time
	RoomID    *string
	TeacherID *string
	Mode      *string
	Force     bool
}

// Update edits an open session after checking room/teacher conflicts.
func (s *Service) Update(ctx context.Context, id string, in UpdateInput) (*domain.Session, error) {
	sess, err := s.store.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if err := requireOpen(sess.Status); err != nil {
		return nil, err
	}
	next := *sess
	set := bson.M{}
	if in.StartsAt != nil {
		next.StartsAt = in.StartsAt.UTC()
		set["startsAt"] = next.StartsAt
	}
	if in.EndsAt != nil {
		next.EndsAt = in.EndsAt.UTC()
		set["endsAt"] = next.EndsAt
	}
	if in.RoomID != nil {
		next.RoomID = *in.RoomID
		set["roomId"] = next.RoomID
	}
	if in.TeacherID != nil {
		next.TeacherID = *in.TeacherID
		set["teacherId"] = next.TeacherID
	}
	if in.Mode != nil {
		if *in.Mode != domain.ModeInPerson && *in.Mode != domain.ModeOnline {
			return nil, apperr.Validation("mode must be inperson or online")
		}
		set["mode"] = *in.Mode
	}
	if len(set) == 0 {
		return nil, apperr.BadRequest("no fields to update")
	}
	if !next.EndsAt.After(next.StartsAt) {
		return nil, apperr.Validation("endsAt must be after startsAt")
	}
	if err := s.checkSlot(ctx, &next, id, in.Force); err != nil {
		return nil, err
	}
	if err := s.store.Update(ctx, id, set); err != nil {
		return nil, err
	}
	s.deps.Bus.Publish(ctx, events.TopicCourseSessions, events.CourseSessionsChanged{CourseID: sess.CourseID})
	return s.store.Get(ctx, id)
}

// checkSlot blocks (409) on room/teacher conflicts unless force is set.
func (s *Service) checkSlot(ctx context.Context, sess *domain.Session, excludeID string, force bool) error {
	got, err := s.deps.Checker.CheckSlot(ctx, scheduling.Slot{CourseID: sess.CourseID, RoomID: sess.RoomID, TeacherID: sess.TeacherID,
		Start: sess.StartsAt, End: sess.EndsAt, ExcludeSessionID: excludeID})
	if err != nil {
		return err
	}
	if len(got) > 0 && !force {
		return apperr.Conflict("room or teacher conflict").WithCode("schedule_conflict").WithDetails(got)
	}
	return nil
}

// SetTopic sets the headline/topic of a session.
func (s *Service) SetTopic(ctx context.Context, id, topic string) error {
	return s.store.Update(ctx, id, bson.M{"topic": strings.TrimSpace(topic)})
}

// MakeupInput describes a makeup session for a suspended/cancelled/not-held one.
type MakeupInput struct {
	OriginalID string
	StartsAt   time.Time
	EndsAt     time.Time
	Mode       string
	RoomID     string
	TeacherID  string
	Force      bool
}

// CreateMakeup creates a makeup session that keeps the original's number.
func (s *Service) CreateMakeup(ctx context.Context, courseID string, in MakeupInput, by string) (*domain.Session, error) {
	orig, err := s.store.Get(ctx, in.OriginalID)
	if err != nil {
		return nil, err
	}
	if orig.CourseID != courseID {
		return nil, apperr.NotFound("session")
	}
	switch orig.Status {
	case domain.SessionSuspended, domain.SessionCancelled, domain.SessionNotHeld:
	default:
		return nil, apperr.Conflict("only suspended, cancelled or not-held sessions can have a makeup")
	}
	if !in.EndsAt.After(in.StartsAt) || (in.Mode != domain.ModeInPerson && in.Mode != domain.ModeOnline) {
		return nil, apperr.Validation("valid startsAt/endsAt and mode are required")
	}
	m := &domain.Session{CourseID: courseID, Number: orig.Number, IsMakeup: true, MakeupOf: orig.ID, StartsAt: in.StartsAt.UTC(),
		EndsAt: in.EndsAt.UTC(), Mode: in.Mode, RoomID: in.RoomID, TeacherID: orElse(in.TeacherID, orig.TeacherID),
		Topic: orig.Topic, Status: domain.SessionPlanned}
	m.CreatedBy = by
	if err := s.checkSlot(ctx, m, "", in.Force); err != nil {
		return nil, err
	}
	if err := s.store.Insert(ctx, m); err != nil {
		return nil, err
	}
	s.deps.Bus.Publish(ctx, events.TopicCourseSessions, events.CourseSessionsChanged{CourseID: courseID})
	return m, nil
}

// orElse returns v unless it is empty, in which case it returns def.
func orElse(v, def string) string {
	if v == "" {
		return def
	}
	return v
}
