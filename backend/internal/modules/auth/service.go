// Package auth implements OTP activation, password/OTP login, rotating
// refresh tokens, per-device sessions (max 3), lockout, impersonation and
// the bearer-token verifier used by the HTTP router.
package auth

import (
	"context"
	"sync"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/mongox"
)

// UserDirectory is the subset of the users module that auth needs.
type UserDirectory interface {
	ByPhone(ctx context.Context, phone string) (*domain.User, error)
	Get(ctx context.Context, id string) (*domain.User, error)
	SetStatus(ctx context.Context, id string, status domain.UserStatus) error
}

// OTPSender delivers one-time codes (implemented by the sms module).
type OTPSender interface {
	SendOTP(ctx context.Context, to, code string) error
}

// SettingsReader gives access to application settings.
type SettingsReader interface {
	App(ctx context.Context) (domain.AppSettings, error)
}

// Options are the token and OTP parameters taken from configuration.
type Options struct {
	Secret         []byte
	AccessTTL      time.Duration
	RefreshTTL     time.Duration
	ImpersonateTTL time.Duration
	OTPTTL         time.Duration
	OTPMaxAttempts int
}

// Service holds all authentication state and logic.
type Service struct {
	creds    *mongox.Store[domain.Credential]
	otps     *mongox.Store[domain.OTP]
	sessions *mongox.Store[domain.AuthSession]
	events   *mongox.Store[domain.LoginEvent]
	users    UserDirectory
	sms      OTPSender
	settings SettingsReader
	audit    *audit.Service
	opts     Options
	hier     authctx.Hierarchy

	mu    sync.Mutex
	valid map[string]validEntry
}

// validEntry caches a successful session check for a short time.
type validEntry struct {
	userID string
	until  time.Time
}

// NewService creates the auth service.
func NewService(c *mongox.Client, users UserDirectory, sms OTPSender, st SettingsReader, a *audit.Service, o Options) *Service {
	return &Service{
		creds:    mongox.NewStore[domain.Credential](c.DB, domain.ColCredentials),
		otps:     mongox.NewStore[domain.OTP](c.DB, domain.ColOTPs),
		sessions: mongox.NewStore[domain.AuthSession](c.DB, domain.ColAuthSessions),
		events:   mongox.NewStore[domain.LoginEvent](c.DB, domain.ColLoginEvents),
		users:    users, sms: sms, settings: st, audit: a, opts: o,
		valid: map[string]validEntry{},
	}
}

// SetHierarchy wires the account hierarchy used to authorize impersonation
// (after construction, to avoid an import cycle with rbac). Without it
// impersonation is refused.
func (s *Service) SetHierarchy(h authctx.Hierarchy) { s.hier = h }

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.otps.Col(), mongox.Idx("phone", "purpose", "-createdAt"), mongox.TTL("purgeAt", 0)); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.sessions.Col(), mongox.Idx("userId", "revokedAt")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.events.Col(), mongox.Idx("-createdAt"), mongox.Idx("userId", "-createdAt"), mongox.Idx("success", "-createdAt"))
}

// defaultRefreshTTL applies when no (or a non-positive) refresh TTL is configured.
const defaultRefreshTTL = 30 * 24 * time.Hour

// Subscribe registers event handlers: deactivated users and users whose phone
// number was changed lose all sessions.
func (s *Service) Subscribe(bus *events.Bus) {
	bus.Subscribe(events.TopicUserDeactivated, func(ctx context.Context, payload any) error {
		if p, ok := payload.(events.UserDeactivated); ok {
			return s.RevokeAll(ctx, p.UserID, "account_deactivated", "")
		}
		return nil
	})
	bus.Subscribe(events.TopicUserPhoneChanged, func(ctx context.Context, payload any) error {
		if p, ok := payload.(events.UserPhoneChanged); ok {
			return s.RevokeAll(ctx, p.UserID, "phone_changed", "")
		}
		return nil
	})
}
