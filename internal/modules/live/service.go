// Package live integrates the self-hosted LiveKit server: it issues join
// tokens (checking membership, session window and bans), moderates rooms,
// manages bans, starts automatic room-composite recording and processes
// LiveKit webhooks (join logs, recording completion).
package live

import (
	"context"
	"time"

	"khajenasir-man/internal/config"
	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/sessions"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/livekit"
	"khajenasir-man/internal/platform/mongox"
)

// SessionControl reads sessions and changes their status (implemented by sessions).
type SessionControl interface {
	Get(ctx context.Context, id string) (*domain.Session, error)
	Transition(ctx context.Context, id string, in sessions.TransitionInput) (*domain.Session, error)
}

// CourseSource reads courses and membership (implemented by courses).
type CourseSource interface {
	Get(ctx context.Context, id string) (*domain.Course, error)
	IsMember(ctx context.Context, courseID, personID string) bool
}

// Directory resolves display names (implemented by users).
type Directory interface {
	DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
}

// Timing of the join window around a session.
const (
	joinEarly = 15 * time.Minute
	joinLate  = 30 * time.Minute
	tokenTTL  = 6 * time.Hour
)

// Service implements live-class logic.
type Service struct {
	lk       *livekit.Client
	cfg      config.LiveKitConfig
	sessions SessionControl
	courses  CourseSource
	dir      Directory
	bans     *mongox.Store[domain.BanRecord]
	joins    *mongox.Store[domain.LiveJoinLog]
	recs     *mongox.Store[domain.Recording]
	sessCol  *mongox.Store[domain.Session]
}

// NewService creates the live service.
func NewService(c *mongox.Client, lk *livekit.Client, cfg config.LiveKitConfig, s SessionControl, co CourseSource, d Directory) *Service {
	return &Service{
		lk: lk, cfg: cfg, sessions: s, courses: co, dir: d,
		bans:    mongox.NewStore[domain.BanRecord](c.DB, domain.ColBans),
		joins:   mongox.NewStore[domain.LiveJoinLog](c.DB, domain.ColJoinLogs),
		recs:    mongox.NewStore[domain.Recording](c.DB, domain.ColRecordings),
		sessCol: mongox.NewStore[domain.Session](c.DB, domain.ColSessions),
	}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.bans.Col(), mongox.Idx("userId", "revokedAt"), mongox.Idx("courseId")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.joins.Col(), mongox.Idx("sessionId", "at"), mongox.Idx("userId", "-at")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.recs.Col(), mongox.Idx("sessionId"), mongox.UniqueString("egressId"), mongox.Idx("courseId", "status"))
}

// roomName is the deterministic LiveKit room name of a session.
func roomName(sessionID string) string { return "s-" + sessionID }

// sessionOfRoom extracts the session ID from a room name ("" if not ours).
func sessionOfRoom(room string) string {
	if len(room) > 2 && room[:2] == "s-" {
		return room[2:]
	}
	return ""
}

// identityOf is the LiveKit participant identity of a user.
func identityOf(userID string) string { return "u:" + userID }

// userOfIdentity extracts the user ID from a participant identity.
func userOfIdentity(identity string) string {
	if len(identity) > 2 && identity[:2] == "u:" {
		return identity[2:]
	}
	return ""
}

// enabled returns an error when LiveKit is not configured.
func (s *Service) enabled() error {
	if !s.lk.Enabled() {
		return apperr.New(503, "livekit_disabled", "the live-class server is not configured")
	}
	return nil
}
