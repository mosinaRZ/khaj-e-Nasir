package auth

import (
	"context"
	"errors"
	"log/slog"
	"time"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo"
	"go.mongodb.org/mongo-driver/mongo/options"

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
// phone belongs to an account (same status, same timing, delivery in the
// background); per-phone limits (1/min, 5/hour) apply.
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
	// a newer code replaces every older unused one of the same phone and purpose
	if _, err := s.otps.Raw(ctx, bson.M{"phone": p, "purpose": purpose, "usedAt": nil, "_id": bson.M{"$ne": row.ID}},
		bson.M{"$set": bson.M{"usedAt": now}}, true); err != nil {
		return err
	}
	// Delivery runs in the background so that the response time and the status
	// code are the same for numbers with and without an account; a failed
	// delivery is logged and the user simply requests a new code.
	go s.deliverOTP(context.WithoutCancel(ctx), p, code)
	return nil
}

// deliverOTP sends the code by SMS and logs a failure.
func (s *Service) deliverOTP(ctx context.Context, to, code string) {
	ctx, cancel := context.WithTimeout(ctx, 20*time.Second)
	defer cancel()
	if err := s.sms.SendOTP(ctx, to, code); err != nil {
		slog.Error("auth: could not deliver the verification code", "err", err)
	}
}

// purposeAllowed checks that the OTP purpose fits the account status.
func purposeAllowed(purpose string, st domain.UserStatus) bool {
	if purpose == domain.OTPActivate {
		return st == domain.UserPending
	}
	return st == domain.UserActive
}

// verifyOTP consumes a valid code or returns a generic Unauthorized error.
//
// The newest unused, unexpired code of the phone and purpose is the only one
// that can match (asking for a second code invalidates the first). Counting
// the attempt and checking the attempt limit happen in one atomic update, so
// parallel requests cannot exceed OTPMaxAttempts, and marking the code used is
// conditional, so one code can never be accepted twice.
func (s *Service) verifyOTP(ctx context.Context, p, purpose, code string) error {
	bad := apperr.Unauthorized("invalid or expired code").WithCode("invalid_otp")
	now := timex.Now()
	var row domain.OTP
	err := s.otps.Col().FindOneAndUpdate(ctx,
		bson.M{"phone": p, "purpose": purpose, "usedAt": nil, "deletedAt": nil,
			"expiresAt": bson.M{"$gt": now}, "attempts": bson.M{"$lt": s.opts.OTPMaxAttempts}},
		bson.M{"$inc": bson.M{"attempts": 1, "version": 1}, "$set": bson.M{"updatedAt": now}},
		options.FindOneAndUpdate().
			SetSort(bson.D{{Key: "createdAt", Value: -1}}).
			SetReturnDocument(options.After)).Decode(&row)
	if errors.Is(err, mongo.ErrNoDocuments) {
		return bad
	}
	if err != nil {
		return err
	}
	if !secure.EqualString(row.CodeHash, otpHash(p, purpose, code)) {
		return bad
	}
	res, err := s.otps.Col().UpdateOne(ctx, bson.M{"_id": row.ID, "usedAt": nil},
		bson.M{"$set": bson.M{"usedAt": now, "updatedAt": now}, "$inc": bson.M{"version": 1}})
	if err != nil {
		return err
	}
	if res.MatchedCount == 0 {
		return bad
	}
	return nil
}
