package live

import (
	"context"
	"log/slog"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/sessions"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/livekit"
)

// JoinResult is everything a client needs to connect to the live room.
type JoinResult struct {
	URL             string    `json:"url"`
	Token           string    `json:"token"`
	Room            string    `json:"room"`
	Identity        string    `json:"identity"`
	Role            string    `json:"role"` // host | participant
	ExpiresAt       time.Time `json:"expiresAt"`
	RecordingNotice bool      `json:"recordingNotice"`
}

// Join validates a join request and returns a LiveKit token. The caller's
// authorization (live.host / live.join) is checked by the handler.
func (s *Service) Join(ctx context.Context, sessionID, userID string, host bool) (*JoinResult, error) {
	if err := s.enabled(); err != nil {
		return nil, err
	}
	sess, err := s.sessions.Get(ctx, sessionID)
	if err != nil {
		return nil, err
	}
	if sess.Mode != domain.ModeOnline {
		return nil, apperr.Conflict("this session is not an online session")
	}
	if sess.Status != domain.SessionPlanned && sess.Status != domain.SessionInProgress {
		return nil, apperr.Conflict("the session is " + sess.Status)
	}
	now := timex.Now()
	if now.Before(sess.StartsAt.Add(-joinEarly)) || now.After(sess.EndsAt.Add(joinLate)) {
		return nil, apperr.Conflict("the room is open from 15 minutes before the start until 30 minutes after the end").WithCode("outside_join_window")
	}
	if !host {
		if !s.courses.IsMember(ctx, sess.CourseID, userID) {
			return nil, apperr.Forbidden("you are not a member of this course")
		}
		if banned, err := s.isBanned(ctx, userID, sess.CourseID, sess.ID, "live"); err != nil {
			return nil, err
		} else if banned {
			return nil, apperr.Forbidden("you are banned from live sessions").WithCode("banned")
		}
	}
	names, _ := s.dir.DisplayNames(ctx, []string{userID})
	room := roomName(sess.ID)
	// Only the host may publish audio/video; students join as listeners and can
	// use the data channel (chat). Giving every participant CanPublish would let
	// any student take over the class.
	grant := livekit.Grant{Room: room, CanPublish: host, CanSubscribe: true, CanPublishData: true, RoomAdmin: host}
	token, err := s.lk.JoinToken(identityOf(userID), names[userID], grant, tokenTTL)
	if err != nil {
		return nil, err
	}
	if host && sess.Status == domain.SessionPlanned {
		if _, err := s.sessions.Transition(ctx, sess.ID, sessions.TransitionInput{To: domain.SessionInProgress}); err != nil {
			return nil, err
		}
	}
	role := "participant"
	if host {
		role = "host"
	}
	return &JoinResult{URL: s.lk.URL, Token: token, Room: room, Identity: identityOf(userID), Role: role,
		ExpiresAt: now.Add(tokenTTL), RecordingNotice: true}, nil
}

// End closes the room and marks an in-progress session as held.
func (s *Service) End(ctx context.Context, sessionID string) error {
	if err := s.enabled(); err != nil {
		return err
	}
	sess, err := s.sessions.Get(ctx, sessionID)
	if err != nil {
		return err
	}
	if err := s.lk.DeleteRoom(ctx, roomName(sessionID)); err != nil {
		slog.Debug("live: delete room (it may already be gone)", "session", sessionID, "err", err)
	}
	if sess.Status == domain.SessionInProgress {
		_, err = s.sessions.Transition(ctx, sessionID, sessions.TransitionInput{To: domain.SessionHeld})
	}
	return err
}

// Kick removes a participant from the live room of a session.
func (s *Service) Kick(ctx context.Context, sessionID, userID string) error {
	if err := s.enabled(); err != nil {
		return err
	}
	return s.lk.RemoveParticipant(ctx, roomName(sessionID), identityOf(userID))
}

// Mute mutes or unmutes one published track of a participant.
func (s *Service) Mute(ctx context.Context, sessionID, userID, trackSid string, muted bool) error {
	if err := s.enabled(); err != nil {
		return err
	}
	return s.lk.MutePublishedTrack(ctx, roomName(sessionID), identityOf(userID), trackSid, muted)
}
