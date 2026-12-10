package live

import (
	"context"
	"log/slog"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// BanInput describes a ban request.
type BanInput struct {
	UserID   string     `json:"userId"`
	CourseID string     `json:"courseId"` // empty = every course
	Scope    string     `json:"scope"`    // live | exam | all
	Until    *time.Time `json:"until"`
	Sessions *int       `json:"sessions"` // ban for the next N sessions
	Reason   string     `json:"reason"`
}

// CreateBan stores a ban and immediately removes the user from any live
// session in progress that the ban covers.
func (s *Service) CreateBan(ctx context.Context, in BanInput, by string) (*domain.BanRecord, error) {
	if in.UserID == "" {
		return nil, apperr.Validation("userId is required")
	}
	if in.Scope != "live" && in.Scope != "exam" && in.Scope != "all" {
		return nil, apperr.Validation("scope must be live, exam or all")
	}
	if in.Until != nil && !in.Until.After(timex.Now()) {
		return nil, apperr.Validation("until must be in the future")
	}
	if in.Sessions != nil && (*in.Sessions < 1 || *in.Sessions > 100) {
		return nil, apperr.Validation("sessions must be between 1 and 100")
	}
	b := &domain.BanRecord{UserID: in.UserID, CourseID: in.CourseID, Scope: in.Scope, From: timex.Now(), SessionsLeft: in.Sessions,
		Reason: in.Reason, By: by}
	if in.Until != nil {
		u := in.Until.UTC()
		b.Until = &u
	}
	b.CreatedBy = by
	if err := s.bans.Insert(ctx, b); err != nil {
		return nil, err
	}
	if in.Scope != "exam" {
		s.kickFromLive(ctx, b)
	}
	return b, nil
}

// kickFromLive removes the banned user from in-progress online sessions.
func (s *Service) kickFromLive(ctx context.Context, b *domain.BanRecord) {
	if !s.lk.Enabled() {
		return
	}
	q := bson.M{"status": domain.SessionInProgress, "mode": domain.ModeOnline}
	if b.CourseID != "" {
		q["courseId"] = b.CourseID
	}
	list, err := s.sessCol.Find(ctx, q, mongox.FindOpts{Limit: 20})
	if err != nil {
		slog.Error("live: ban kick lookup failed", "err", err)
		return
	}
	for _, sess := range list {
		if !s.courses.IsMember(ctx, sess.CourseID, b.UserID) {
			continue
		}
		if err := s.Kick(ctx, sess.ID, b.UserID); err != nil {
			slog.Warn("live: ban kick failed (user may not be in the room)", "session", sess.ID, "err", err)
		}
	}
}

// RevokeBan lifts a ban.
func (s *Service) RevokeBan(ctx context.Context, id string) error {
	return s.bans.Update(ctx, id, bson.M{"revokedAt": timex.Now()})
}

// GetBan returns one ban.
func (s *Service) GetBan(ctx context.Context, id string) (*domain.BanRecord, error) {
	return s.bans.Get(ctx, id)
}

// ListBans returns bans (optionally only active ones, or for one user/course).
func (s *Service) ListBans(ctx context.Context, userID, courseID string, activeOnly bool) ([]domain.BanRecord, error) {
	q := bson.M{}
	if userID != "" {
		q["userId"] = userID
	}
	if courseID != "" {
		q["courseId"] = courseID
	}
	if activeOnly {
		q["revokedAt"] = nil
		q["$or"] = []bson.M{{"until": nil}, {"until": bson.M{"$gt": timex.Now()}}}
	}
	return s.bans.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}, Limit: 300})
}

// IsBannedFromExams lets the future exam system check exam bans.
func (s *Service) IsBannedFromExams(ctx context.Context, userID, courseID string) (bool, error) {
	return s.isBanned(ctx, userID, courseID, "", "exam")
}

// isBanned reports whether an active ban blocks the user. Bans limited to a
// number of sessions are consumed once per distinct session.
func (s *Service) isBanned(ctx context.Context, userID, courseID, sessionID, scope string) (bool, error) {
	now := timex.Now()
	list, err := s.bans.Find(ctx, bson.M{"userId": userID, "revokedAt": nil, "scope": bson.M{"$in": []string{scope, "all"}},
		"$and": []bson.M{
			{"$or": []bson.M{{"courseId": ""}, {"courseId": nil}, {"courseId": courseID}}},
			{"$or": []bson.M{{"until": nil}, {"until": bson.M{"$gt": now}}}},
		}}, mongox.FindOpts{})
	if err != nil {
		return false, err
	}
	for _, b := range list {
		if b.SessionsLeft == nil {
			return true, nil
		}
		for _, counted := range b.CountedSessions {
			if counted == sessionID && sessionID != "" {
				return true, nil
			}
		}
		if *b.SessionsLeft > 0 && sessionID != "" {
			_, err := s.bans.Raw(ctx, bson.M{"_id": b.ID}, bson.M{"$inc": bson.M{"sessionsLeft": -1}, "$push": bson.M{"countedSessions": sessionID}}, false)
			return true, err
		}
	}
	return false, nil
}
