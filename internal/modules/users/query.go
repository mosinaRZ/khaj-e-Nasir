package users

import (
	"context"
	"regexp"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/mongox"
)

// ListFilter narrows the user list.
type ListFilter struct {
	Query    string
	Kind     string
	Status   string
	CourseID string
}

// List returns a page of users matching the filter, ordered by name.
func (s *Service) List(ctx context.Context, f ListFilter, page, limit int) (*mongox.Page[domain.User], error) {
	q := bson.M{}
	if f.Kind != "" {
		q["kind"] = f.Kind
	}
	if f.Status != "" {
		q["status"] = f.Status
	}
	if f.Query != "" {
		rx := bson.M{"$regex": regexp.QuoteMeta(strings.TrimSpace(f.Query)), "$options": "i"}
		q["$or"] = []bson.M{{"firstName": rx}, {"lastName": rx}, {"phone": rx}, {"nationalId": rx}}
	}
	if f.CourseID != "" {
		enrs, err := s.enrs.Find(ctx, bson.M{"courseId": f.CourseID, "status": domain.EnrollActive}, mongox.FindOpts{})
		if err != nil {
			return nil, err
		}
		ids := make([]string, 0, len(enrs))
		for _, e := range enrs {
			ids = append(ids, e.StudentID)
		}
		q["_id"] = bson.M{"$in": ids}
	}
	return s.users.FindPage(ctx, q, bson.D{{Key: "lastName", Value: 1}, {Key: "firstName", Value: 1}}, page, limit)
}

// ActiveStudentNames returns ID -> full name for every student that is not
// deactivated (used by the leaderboard and reports).
func (s *Service) ActiveStudentNames(ctx context.Context) (map[string]string, error) {
	list, err := s.users.Find(ctx, bson.M{"kind": domain.KindStudent, "status": bson.M{"$ne": domain.UserInactive}}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	out := make(map[string]string, len(list))
	for _, u := range list {
		out[u.ID] = u.FullName()
	}
	return out, nil
}

// ActiveUserIDs returns the IDs of all users that can receive notifications
// (not deactivated); used for institute-wide announcements.
func (s *Service) ActiveUserIDs(ctx context.Context) ([]string, error) {
	list, err := s.users.Find(ctx, bson.M{"status": bson.M{"$ne": domain.UserInactive}}, mongox.FindOpts{Projection: bson.M{"_id": 1}})
	if err != nil {
		return nil, err
	}
	ids := make([]string, 0, len(list))
	for _, u := range list {
		ids = append(ids, u.ID)
	}
	return ids, nil
}

// CountByKind returns the number of non-deactivated users per kind.
func (s *Service) CountByKind(ctx context.Context) (map[string]int64, error) {
	out := map[string]int64{}
	for _, k := range []domain.UserKind{domain.KindStudent, domain.KindGuardian, domain.KindStaff} {
		n, err := s.users.Count(ctx, bson.M{"kind": k, "status": bson.M{"$ne": domain.UserInactive}})
		if err != nil {
			return nil, err
		}
		out[string(k)] = n
	}
	return out, nil
}
