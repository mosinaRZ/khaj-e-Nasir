package rbac

import (
	"context"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
)

// holdsAll reports whether the actor effectively holds every permission that
// is carried by the given entries. Self-scoped entries (the student and
// guardian roles) are ignored: they only describe a person's own data and are
// not privileges that could be escalated to.
func (s *Service) holdsAll(ctx context.Context, actorID string, target []entry) bool {
	for _, e := range target {
		if e.scopeKind == domain.ScopeSelf {
			continue
		}
		if e.all {
			// a wildcard can only be matched by another organisation-wide wildcard
			if !s.IsHead(ctx, actorID) {
				return false
			}
			continue
		}
		for perm := range e.perms {
			ok, err := s.Can(ctx, actorID, perm, authctx.Org())
			if err != nil || !ok {
				return false
			}
		}
	}
	return true
}

// CanManageUser enforces the account hierarchy used by every endpoint that
// modifies another person: the head may manage anyone, everybody else may
// only manage users whose privileges are a subset of their own. A user who is
// head can therefore never be edited, re-phoned or deactivated by a manager,
// which would otherwise allow taking over the account (change the phone
// number, request an OTP, log in).
func (s *Service) CanManageUser(ctx context.Context, actorID, targetID string) error {
	if actorID == "" || targetID == "" {
		return apperr.Forbidden("you may not manage this user")
	}
	if s.IsHead(ctx, actorID) {
		return nil
	}
	if actorID == targetID {
		return apperr.Forbidden("you cannot modify your own account").WithCode("hierarchy_violation")
	}
	if s.IsHead(ctx, targetID) {
		return apperr.Forbidden("only the head can manage the head").WithCode("hierarchy_violation")
	}
	target, err := s.effective(ctx, targetID)
	if err != nil {
		return err
	}
	if !s.holdsAll(ctx, actorID, target) {
		return apperr.Forbidden("you may not manage a user who holds permissions you do not have").WithCode("hierarchy_violation")
	}
	return nil
}

// CanImpersonate is stricter than CanManageUser: nobody (not even the head) may
// act as a head, and the actor must hold every permission of the target, so an
// impersonation can never widen what the actor is able to do.
func (s *Service) CanImpersonate(ctx context.Context, actorID, targetID string) error {
	if actorID == "" || targetID == "" || actorID == targetID {
		return apperr.Forbidden("you may not impersonate this user")
	}
	if s.IsHead(ctx, targetID) {
		return apperr.Forbidden("the head cannot be impersonated").WithCode("hierarchy_violation")
	}
	target, err := s.effective(ctx, targetID)
	if err != nil {
		return err
	}
	if s.IsHead(ctx, actorID) {
		return nil
	}
	if !s.holdsAll(ctx, actorID, target) {
		return apperr.Forbidden("you may not impersonate a user who holds permissions you do not have").WithCode("hierarchy_violation")
	}
	return nil
}
