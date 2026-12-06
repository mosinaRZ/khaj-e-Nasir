package users

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// AddChild links a student profile to a guardian account.
func (s *Service) AddChild(ctx context.Context, guardianID, studentID, by string) error {
	g, err := s.users.Get(ctx, guardianID)
	if err != nil {
		return err
	}
	st, err := s.users.Get(ctx, studentID)
	if err != nil {
		return err
	}
	if g.Kind != domain.KindGuardian || st.Kind != domain.KindStudent {
		return apperr.Validation("relation must link a guardian to a student")
	}
	rel := &domain.Relation{GuardianID: guardianID, StudentID: studentID}
	rel.CreatedBy = by
	return s.rels.Insert(ctx, rel)
}

// RemoveChild unlinks a student from a guardian.
func (s *Service) RemoveChild(ctx context.Context, guardianID, studentID string) error {
	r, err := s.rels.FindOne(ctx, bson.M{"guardianId": guardianID, "studentId": studentID})
	if err != nil {
		return err
	}
	return s.rels.SoftDelete(ctx, r.ID)
}

// ChildrenOf returns the student IDs linked to a guardian.
func (s *Service) ChildrenOf(ctx context.Context, guardianID string) ([]string, error) {
	rels, err := s.rels.Find(ctx, bson.M{"guardianId": guardianID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	ids := make([]string, 0, len(rels))
	for _, r := range rels {
		ids = append(ids, r.StudentID)
	}
	return ids, nil
}

// GuardiansOf returns the guardian IDs linked to a student.
func (s *Service) GuardiansOf(ctx context.Context, studentID string) ([]string, error) {
	rels, err := s.rels.Find(ctx, bson.M{"studentId": studentID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	ids := make([]string, 0, len(rels))
	for _, r := range rels {
		ids = append(ids, r.GuardianID)
	}
	return ids, nil
}

// IsGuardianOf reports whether guardianID is linked to studentID.
func (s *Service) IsGuardianOf(ctx context.Context, guardianID, studentID string) bool {
	ok, err := s.rels.Exists(ctx, bson.M{"guardianId": guardianID, "studentId": studentID})
	return err == nil && ok
}

// Subjects returns the person IDs whose data a user may act on as "self":
// the user and, for guardians, all linked children.
func (s *Service) Subjects(ctx context.Context, userID string) ([]string, error) {
	kids, err := s.ChildrenOf(ctx, userID)
	if err != nil {
		return nil, err
	}
	return append([]string{userID}, kids...), nil
}

// PhonesFor returns the distinct phone numbers of the given users and,
// optionally, of their guardians (students without a phone are covered
// by the guardian's number).
func (s *Service) PhonesFor(ctx context.Context, userIDs []string, includeGuardians bool) ([]string, error) {
	ids := append([]string(nil), userIDs...)
	if includeGuardians {
		for _, id := range userIDs {
			gs, err := s.GuardiansOf(ctx, id)
			if err != nil {
				return nil, err
			}
			ids = append(ids, gs...)
		}
	}
	list, err := s.users.GetMany(ctx, ids)
	if err != nil {
		return nil, err
	}
	seen := map[string]bool{}
	out := []string{}
	for _, u := range list {
		if u.Phone != "" && !seen[u.Phone] {
			seen[u.Phone] = true
			out = append(out, u.Phone)
		}
	}
	return out, nil
}
