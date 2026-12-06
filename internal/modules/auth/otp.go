package auth

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/phone"
	"khajenasir-man/internal/pkg/secure"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
)

// otpHash derives the stored hash of a code bound to phone and purpose.
func otpHash(phone, purpose, code string) string {
	return secure.SHA256Hex(phone + "|" + purpose + "|" + code)
}

// RequestOTP sends a one-time code. The response never reveals whether the
// phone belongs to an account; per-phone limits (1/min, 5/hour) apply.
func (s *Service) RequestOTP(ctx context.Context, rawPhone, purpose string) error {
	p, err := phone.Normalize(rawPhone)
	if err != nil {
		return apperr.Validation(err.Error())
	}
	switch purpose {
	case domain.OTPActivate, domain.OTPLogin, domain.OTPReset, domain.OTPDeviceReplace:
	default:
		return apperr.Validation("purpose must be activate, login, reset or device_replace")
	}
	now := timex.Now()
	recent, err := s.otps.Count(ctx, bson.M{"phone": p, "createdAt": bson.M{"$gte": now.Add(-time.Minute)}})
	if err != nil {
		return err
	}
	hourly, err := s.otps.Count(ctx, bson.M{"phone": p, "createdAt": bson.M{"$gte": now.Add(-time.Hour)}})
	if err != nil {
		return err
	}
	if recent > 0 || hourly >= 5 {
		return apperr.TooMany("a code was requested recently, please wait")
	}
	u, err := s.users.ByPhone(ctx, p)
	if err != nil || u == nil || !purposeAllowed(purpose, u.Status) {
		return err
	}
	code := secure.RandomDigits(6)
	row := &domain.OTP{Phone: p, Purpose: purpose, CodeHash: otpHash(p, purpose, code),
		ExpiresAt: now.Add(s.opts.OTPTTL), PurgeAt: now.Add(time.Hour)}
	if err := s.otps.Insert(ctx, row); err != nil {
		return err
	}
	if err := s.sms.SendOTP(ctx, p, code); err != nil {
		return apperr.New(502, "sms_failed", "could not send the verification code")
	}
	return nil
}

// purposeAllowed checks that the OTP purpose fits the account status.
func purposeAllowed(purpose string, st domain.UserStatus) bool {
	if purpose == domain.OTPActivate {
		return st == domain.UserPending
	}
	return st == domain.UserActive
}

// verifyOTP consumes a valid code or returns a generic Unauthorized error.
func (s *Service) verifyOTP(ctx context.Context, p, purpose, code string) error {
	bad := apperr.Unauthorized("invalid or expired code").WithCode("invalid_otp")
	row, err := s.otps.FindOneOrNil(ctx, bson.M{"phone": p, "purpose": purpose, "usedAt": nil, "expiresAt": bson.M{"$gt": timex.Now()}})
	if err != nil {
		return err
	}
	if row == nil || row.Attempts >= s.opts.OTPMaxAttempts {
		return bad
	}
	if _, err := s.otps.Raw(ctx, bson.M{"_id": row.ID}, bson.M{"$inc": bson.M{"attempts": 1}}, false); err != nil {
		return err
	}
	if !secure.EqualString(row.CodeHash, otpHash(p, purpose, code)) {
		return bad
	}
	return s.otps.Update(ctx, row.ID, bson.M{"usedAt": timex.Now()})
}
