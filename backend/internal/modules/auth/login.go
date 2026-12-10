package auth

import (
	"context"
	"log/slog"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo/options"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/phone"
	"khajenasir-man/internal/pkg/pwhash"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/logx"
	"khajenasir-man/internal/platform/mongox"
)

// Lockout policy: 5 consecutive failures lock the account for 15 minutes.
const (
	maxFailures  = 5
	lockDuration = 15 * time.Minute
)

// LoginInput is a password login request.
type LoginInput struct {
	Phone           string     `json:"phone"`
	Password        string     `json:"password"`
	Device          DeviceInfo `json:"device"`
	ReplaceDeviceID string     `json:"replaceDeviceId"`
	OTP             string     `json:"otp"`
}

// OTPLoginInput is an OTP login request.
type OTPLoginInput struct {
	Phone           string     `json:"phone"`
	OTP             string     `json:"otp"`
	Device          DeviceInfo `json:"device"`
	ReplaceDeviceID string     `json:"replaceDeviceId"`
}

// ActivateInput activates a pending account and sets its first password.
type ActivateInput struct {
	Phone       string     `json:"phone"`
	OTP         string     `json:"otp"`
	NewPassword string     `json:"newPassword"`
	Device      DeviceInfo `json:"device"`
}

// Activate verifies the OTP, stores the password and logs the user in.
func (s *Service) Activate(ctx context.Context, in ActivateInput) (*TokenPair, error) {
	p, err := phone.Normalize(in.Phone)
	if err != nil {
		return nil, apperr.Validation(err.Error())
	}
	if err := pwhash.CheckStrength(in.NewPassword); err != nil {
		return nil, apperr.Validation(err.Error())
	}
	if err := s.verifyOTP(ctx, p, domain.OTPActivate, in.OTP); err != nil {
		return nil, err
	}
	u, err := s.users.ByPhone(ctx, p)
	if err != nil || u == nil || u.Status != domain.UserPending {
		return nil, apperr.Unauthorized("account cannot be activated").WithCode("invalid_otp")
	}
	if err := s.setPassword(ctx, u.ID, in.NewPassword, true); err != nil {
		return nil, err
	}
	if err := s.users.SetStatus(ctx, u.ID, domain.UserActive); err != nil {
		return nil, err
	}
	u.Status = domain.UserActive
	s.recordEvent(ctx, u.ID, p, true, "activated", false)
	return s.createSession(ctx, u, in.Device)
}

// errInvalidCredentials is the only answer an unauthenticated caller ever gets
// for a failed password login, whatever the reason (unknown number, account not
// activated, inactive, no password set, wrong password).
func errInvalidCredentials() *apperr.Error {
	return apperr.Unauthorized("invalid phone or password").WithCode("invalid_credentials")
}

// LoginPassword authenticates with phone and password. Before the password has
// been verified every failure looks identical and takes the same time, so the
// endpoint cannot be used to find out which phone numbers have an account.
func (s *Service) LoginPassword(ctx context.Context, in LoginInput) (*TokenPair, error) {
	p, err := phone.Normalize(in.Phone)
	if err != nil {
		return nil, apperr.Validation(err.Error())
	}
	u, err := s.users.ByPhone(ctx, p)
	if err != nil {
		return nil, err
	}
	if u == nil {
		pwhash.Burn(in.Password)
		s.recordEvent(ctx, "", p, false, "unknown_phone", false)
		return nil, errInvalidCredentials()
	}
	cred, err := s.creds.FindOneOrNil(ctx, bson.M{"_id": u.ID})
	if err != nil {
		return nil, err
	}
	if cred == nil || cred.PasswordHash == "" || u.Status == domain.UserPending {
		pwhash.Burn(in.Password)
		s.recordEvent(ctx, u.ID, p, false, "not_activated", false)
		return nil, errInvalidCredentials()
	}
	if cred.LockedUntil != nil && cred.LockedUntil.After(timex.Now()) {
		s.recordEvent(ctx, u.ID, p, false, "locked", false)
		return nil, apperr.TooMany("account is temporarily locked").WithCode("account_locked")
	}
	if !pwhash.Verify(in.Password, cred.PasswordHash) {
		s.registerFailure(ctx, u.ID, p)
		return nil, errInvalidCredentials()
	}
	if u.Status == domain.UserInactive {
		// the caller proved they own the account, so telling them is not a leak
		s.recordEvent(ctx, u.ID, p, false, "inactive", false)
		return nil, apperr.Forbidden("account is inactive").WithCode("account_inactive")
	}
	if cred.FailedAttempts > 0 || cred.LockedUntil != nil {
		if err := s.Unlock(ctx, u.ID); err != nil {
			slog.Warn("auth: could not reset the failure counter", "user", u.ID, "err", err)
		}
	}
	return s.finishLogin(ctx, u, p, in.Device, in.ReplaceDeviceID, in.OTP, false)
}

// LoginOTP authenticates with a one-time code sent to the phone. The code is
// verified (and its attempt counted) before the account state is looked at, so
// unknown, pending and inactive numbers all end with the same generic error.
func (s *Service) LoginOTP(ctx context.Context, in OTPLoginInput) (*TokenPair, error) {
	p, err := phone.Normalize(in.Phone)
	if err != nil {
		return nil, apperr.Validation(err.Error())
	}
	u, err := s.users.ByPhone(ctx, p)
	if err != nil {
		return nil, err
	}
	if err := s.verifyOTP(ctx, p, domain.OTPLogin, in.OTP); err != nil {
		uid := ""
		if u != nil {
			uid = u.ID
		}
		s.recordEvent(ctx, uid, p, false, "bad_otp", false)
		return nil, err
	}
	if u == nil || u.Status != domain.UserActive {
		return nil, apperr.Unauthorized("invalid or expired code").WithCode("invalid_otp")
	}
	return s.finishLogin(ctx, u, p, in.Device, in.ReplaceDeviceID, "", true)
}

// registerFailure counts a failed password attempt and locks the account after
// too many. Both steps are single atomic updates, so parallel requests cannot
// slip past the limit by reading the same counter value.
func (s *Service) registerFailure(ctx context.Context, userID, p string) {
	s.recordEvent(ctx, userID, p, false, "bad_password", false)
	now := timex.Now()
	var cred domain.Credential
	err := s.creds.Col().FindOneAndUpdate(ctx, bson.M{"_id": userID},
		bson.M{"$inc": bson.M{"failedAttempts": 1, "version": 1}, "$set": bson.M{"updatedAt": now}},
		options.FindOneAndUpdate().SetReturnDocument(options.After)).Decode(&cred)
	if err != nil {
		slog.Warn("auth: could not count a failed login", "user", userID, "err", err)
		return
	}
	if cred.FailedAttempts < maxFailures {
		return
	}
	// Only the request that finds the counter at the limit locks the account
	// and resets it; later parallel requests match nothing.
	_, err = s.creds.Col().UpdateOne(ctx,
		bson.M{"_id": userID, "failedAttempts": bson.M{"$gte": maxFailures}},
		bson.M{"$set": bson.M{"failedAttempts": 0, "lockedUntil": now.Add(lockDuration), "updatedAt": now},
			"$inc": bson.M{"version": 1}})
	if err != nil {
		slog.Warn("auth: could not lock the account", "user", userID, "err", err)
	}
}

// finishLogin enforces the device limit and creates the session.
func (s *Service) finishLogin(ctx context.Context, u *domain.User, p string, dev DeviceInfo, replaceID, otp string, otpVerified bool) (*TokenPair, error) {
	app, err := s.settings.App(ctx)
	if err != nil {
		return nil, err
	}
	sessions, err := s.activeSessions(ctx, u.ID)
	if err != nil {
		return nil, err
	}
	if len(sessions) >= app.MaxDevices {
		if replaceID == "" {
			return nil, apperr.Conflict("device limit reached; choose a device to log out").WithCode("device_limit").
				WithDetails(map[string]any{"devices": toDeviceViews(sessions, ""), "max": app.MaxDevices})
		}
		if !otpVerified {
			if strings.TrimSpace(otp) == "" {
				return nil, apperr.Forbidden("a verification code is required to replace a device").WithCode("otp_required")
			}
			if err := s.verifyOTP(ctx, p, domain.OTPDeviceReplace, otp); err != nil {
				return nil, err
			}
		}
		if err := s.revokeSession(ctx, u.ID, replaceID, "replaced_by_new_device"); err != nil {
			return nil, err
		}
	}
	unusual := s.isUnusualIP(ctx, u.ID)
	s.recordEvent(ctx, u.ID, p, true, "", unusual)
	if unusual {
		s.audit.RecordMeta(ctx, "auth.unusual_login", "user", u.ID, map[string]any{"ip": authctx.MetaFrom(ctx).IP})
	}
	return s.createSession(ctx, u, dev)
}

// ipPrefix returns the /24 prefix of an IPv4 address (or the full value otherwise).
func ipPrefix(ip string) string {
	parts := strings.Split(ip, ".")
	if len(parts) == 4 {
		return strings.Join(parts[:3], ".")
	}
	return ip
}

// isUnusualIP reports whether the current IP differs from the user's recent successful logins.
func (s *Service) isUnusualIP(ctx context.Context, userID string) bool {
	ip := authctx.MetaFrom(ctx).IP
	if ip == "" {
		return false
	}
	prev, err := s.events.Find(ctx, bson.M{"userId": userID, "success": true}, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}, Limit: 20})
	if err != nil || len(prev) == 0 {
		return false
	}
	for _, e := range prev {
		if ipPrefix(e.IP) == ipPrefix(ip) {
			return false
		}
	}
	return true
}

// recordEvent stores a login attempt for the security dashboard.
func (s *Service) recordEvent(ctx context.Context, userID, p string, ok bool, reason string, unusual bool) {
	m := authctx.MetaFrom(ctx)
	ev := &domain.LoginEvent{UserID: userID, Phone: p, Success: ok, Reason: reason, IP: m.IP, UserAgent: clip(m.UserAgent, 200), Unusual: unusual}
	logx.IfErr(s.events.Insert(ctx, ev), "could not store the login event")
}
