package auth

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/phone"
	"khajenasir-man/internal/pkg/pwhash"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
)

// setPassword hashes and stores a password (creating the credential if needed).
func (s *Service) setPassword(ctx context.Context, userID, password string, activate bool) error {
	hash, err := pwhash.Hash(password)
	if err != nil {
		return err
	}
	cred, err := s.creds.FindOneOrNil(ctx, bson.M{"_id": userID})
	if err != nil {
		return err
	}
	now := timex.Now()
	if cred == nil {
		c := &domain.Credential{PasswordHash: hash}
		c.ID = userID
		if activate {
			c.ActivatedAt = &now
		}
		return s.creds.Insert(ctx, c)
	}
	set := bson.M{"passwordHash": hash, "failedAttempts": 0}
	if activate {
		set["activatedAt"] = now
	}
	if err := s.creds.Update(ctx, userID, set); err != nil {
		return err
	}
	_, err = s.creds.Raw(ctx, bson.M{"_id": userID}, bson.M{"$unset": bson.M{"lockedUntil": ""}}, false)
	return err
}

// ChangePassword changes the caller's password and logs out their other devices.
func (s *Service) ChangePassword(ctx context.Context, userID, currentSession, oldPw, newPw string) error {
	if err := pwhash.CheckStrength(newPw); err != nil {
		return apperr.Validation(err.Error())
	}
	cred, err := s.creds.FindOneOrNil(ctx, bson.M{"_id": userID})
	if err != nil {
		return err
	}
	if cred == nil || !pwhash.Verify(oldPw, cred.PasswordHash) {
		return apperr.Unauthorized("current password is incorrect").WithCode("invalid_credentials")
	}
	if err := s.setPassword(ctx, userID, newPw, false); err != nil {
		return err
	}
	s.audit.RecordMeta(ctx, "auth.password_change", "user", userID, nil)
	return s.RevokeAll(ctx, userID, "password_changed", currentSession)
}

// ResetPassword sets a new password after OTP verification and logs out all devices.
func (s *Service) ResetPassword(ctx context.Context, rawPhone, otp, newPw string) error {
	p, err := phone.Normalize(rawPhone)
	if err != nil {
		return apperr.Validation(err.Error())
	}
	if err := pwhash.CheckStrength(newPw); err != nil {
		return apperr.Validation(err.Error())
	}
	if err := s.verifyOTP(ctx, p, domain.OTPReset, otp); err != nil {
		return err
	}
	u, err := s.users.ByPhone(ctx, p)
	if err != nil || u == nil {
		return apperr.Unauthorized("invalid or expired code").WithCode("invalid_otp")
	}
	if err := s.setPassword(ctx, u.ID, newPw, false); err != nil {
		return err
	}
	s.audit.RecordMeta(ctx, "auth.password_reset", "user", u.ID, nil)
	return s.RevokeAll(ctx, u.ID, "password_reset", "")
}

// Unlock clears a lockout so the user can try again (security dashboard).
func (s *Service) Unlock(ctx context.Context, userID string) error {
	_, err := s.creds.Raw(ctx, bson.M{"_id": userID},
		bson.M{"$set": bson.M{"failedAttempts": 0}, "$unset": bson.M{"lockedUntil": ""}}, false)
	return err
}
