// Package security provides the security dashboard: failed and unusual
// logins, locked accounts, active sessions with forced logout, and recent
// permission changes, all backed by login events and the audit log.
package security

import (
	"context"
	"sort"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// AuthOps are the auth operations the dashboard can trigger.
type AuthOps interface {
	RevokeDevice(ctx context.Context, userID, sessionID, reason string) error
	Unlock(ctx context.Context, userID string) error
}

// Directory resolves display names (implemented by users).
type Directory interface {
	DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
}

// Service builds the security overview.
type Service struct {
	events   *mongox.Store[domain.LoginEvent]
	sessions *mongox.Store[domain.AuthSession]
	creds    *mongox.Store[domain.Credential]
	audit    *mongox.Store[domain.AuditLog]
	auth     AuthOps
	dir      Directory
}

// NewService creates the security service.
func NewService(c *mongox.Client, auth AuthOps, dir Directory) *Service {
	return &Service{
		events:   mongox.NewStore[domain.LoginEvent](c.DB, domain.ColLoginEvents),
		sessions: mongox.NewStore[domain.AuthSession](c.DB, domain.ColAuthSessions),
		creds:    mongox.NewStore[domain.Credential](c.DB, domain.ColCredentials),
		audit:    mongox.NewStore[domain.AuditLog](c.DB, domain.ColAudit),
		auth:     auth, dir: dir,
	}
}

// IPCount counts failed logins per source IP.
type IPCount struct {
	IP    string `json:"ip"`
	Count int    `json:"count"`
}

// LockedAccount is an account that is temporarily locked.
type LockedAccount struct {
	UserID string    `json:"userId"`
	Name   string    `json:"name"`
	Until  time.Time `json:"until"`
}

// Dashboard is the security overview.
type Dashboard struct {
	FailedLogins24h  int64                `json:"failedLogins24h"`
	FailedLogins7d   int64                `json:"failedLogins7d"`
	SuccessLogins24h int64                `json:"successLogins24h"`
	UnusualLogins7d  []domain.LoginEvent  `json:"unusualLogins7d"`
	TopFailingIPs    []IPCount            `json:"topFailingIps24h"`
	LockedAccounts   []LockedAccount      `json:"lockedAccounts"`
	ActiveSessions   int64                `json:"activeSessions"`
	RecentLogins     []domain.LoginEvent  `json:"recentLogins"`
	AccessChanges    []domain.AuditLog    `json:"accessChanges7d"`
}

// accessActions are the audit actions that count as permission/role changes.
var accessActions = []string{"rbac.assign", "rbac.unassign", "rbac.grant", "rbac.revoke", "role.create", "role.update", "role.delete",
	"auth.impersonate", "auth.device_revoke", "ban.create"}

// Build computes the dashboard.
func (s *Service) Build(ctx context.Context) (*Dashboard, error) {
	now := timex.Now()
	d24, d7 := now.Add(-24*time.Hour), now.AddDate(0, 0, -7)
	d := &Dashboard{}
	var err error
	if d.FailedLogins24h, err = s.events.Count(ctx, bson.M{"success": false, "createdAt": bson.M{"$gte": d24}}); err != nil {
		return nil, err
	}
	if d.FailedLogins7d, err = s.events.Count(ctx, bson.M{"success": false, "createdAt": bson.M{"$gte": d7}}); err != nil {
		return nil, err
	}
	if d.SuccessLogins24h, err = s.events.Count(ctx, bson.M{"success": true, "createdAt": bson.M{"$gte": d24}}); err != nil {
		return nil, err
	}
	newest := mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}, Limit: 20}
	if d.UnusualLogins7d, err = s.events.Find(ctx, bson.M{"unusual": true, "createdAt": bson.M{"$gte": d7}}, newest); err != nil {
		return nil, err
	}
	if d.RecentLogins, err = s.events.Find(ctx, bson.M{}, newest); err != nil {
		return nil, err
	}
	if d.AccessChanges, err = s.audit.Find(ctx, bson.M{"action": bson.M{"$in": accessActions}, "createdAt": bson.M{"$gte": d7}}, newest); err != nil {
		return nil, err
	}
	if d.ActiveSessions, err = s.sessions.Count(ctx, bson.M{"revokedAt": nil, "platform": bson.M{"$ne": "impersonation"}}); err != nil {
		return nil, err
	}
	if d.TopFailingIPs, err = s.topFailingIPs(ctx, d24); err != nil {
		return nil, err
	}
	d.LockedAccounts, err = s.locked(ctx, now)
	return d, err
}

// topFailingIPs ranks source IPs by failed logins since a time.
func (s *Service) topFailingIPs(ctx context.Context, since time.Time) ([]IPCount, error) {
	fails, err := s.events.Find(ctx, bson.M{"success": false, "createdAt": bson.M{"$gte": since}}, mongox.FindOpts{Limit: 5000})
	if err != nil {
		return nil, err
	}
	counts := map[string]int{}
	for _, e := range fails {
		counts[e.IP]++
	}
	out := make([]IPCount, 0, len(counts))
	for ip, n := range counts {
		out = append(out, IPCount{IP: ip, Count: n})
	}
	sort.Slice(out, func(i, j int) bool { return out[i].Count > out[j].Count })
	if len(out) > 10 {
		out = out[:10]
	}
	return out, nil
}

// locked lists accounts whose lockout has not expired.
func (s *Service) locked(ctx context.Context, now time.Time) ([]LockedAccount, error) {
	list, err := s.creds.Find(ctx, bson.M{"lockedUntil": bson.M{"$gt": now}}, mongox.FindOpts{Limit: 100})
	if err != nil {
		return nil, err
	}
	ids := make([]string, 0, len(list))
	for _, c := range list {
		ids = append(ids, c.ID)
	}
	names, _ := s.dir.DisplayNames(ctx, ids)
	out := make([]LockedAccount, 0, len(list))
	for _, c := range list {
		out = append(out, LockedAccount{UserID: c.ID, Name: names[c.ID], Until: *c.LockedUntil})
	}
	return out, nil
}

// SessionRow is an active session of any user.
type SessionRow struct {
	domain.AuthSession
	UserName string `json:"userName"`
}

// ActiveSessions lists active sessions (optionally of one user), newest activity first.
func (s *Service) ActiveSessions(ctx context.Context, userID string, limit int) ([]SessionRow, error) {
	q := bson.M{"revokedAt": nil, "platform": bson.M{"$ne": "impersonation"}}
	if userID != "" {
		q["userId"] = userID
	}
	list, err := s.sessions.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "lastSeenAt", Value: -1}}, Limit: int64(limit)})
	if err != nil {
		return nil, err
	}
	ids := make([]string, 0, len(list))
	for _, x := range list {
		ids = append(ids, x.UserID)
	}
	names, _ := s.dir.DisplayNames(ctx, ids)
	out := make([]SessionRow, 0, len(list))
	for _, x := range list {
		out = append(out, SessionRow{AuthSession: x, UserName: names[x.UserID]})
	}
	return out, nil
}

// RevokeSession force-logs-out any session by ID.
func (s *Service) RevokeSession(ctx context.Context, sessionID string) error {
	sess, err := s.sessions.Get(ctx, sessionID)
	if err != nil {
		return err
	}
	return s.auth.RevokeDevice(ctx, sess.UserID, sess.ID, "security_dashboard")
}

// Unlock clears a lockout.
func (s *Service) Unlock(ctx context.Context, userID string) error {
	if userID == "" {
		return apperr.Validation("userId is required")
	}
	return s.auth.Unlock(ctx, userID)
}

// LoginEvents returns a page of login events (filters: success, phone).
func (s *Service) LoginEvents(ctx context.Context, success *bool, phone string, page, limit int) (*mongox.Page[domain.LoginEvent], error) {
	q := bson.M{}
	if success != nil {
		q["success"] = *success
	}
	if phone != "" {
		q["phone"] = phone
	}
	return s.events.FindPage(ctx, q, bson.D{{Key: "createdAt", Value: -1}}, page, limit)
}
