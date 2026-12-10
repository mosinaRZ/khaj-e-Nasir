package courses

import (
	"context"
	"regexp"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/mongox"
)

// ListFilter narrows the course list.
type ListFilter struct {
	Status string
	TermID string
	Query  string
	// VisibleIDs restricts results to these courses when All is false.
	VisibleIDs []string
	All        bool
}

// List returns a page of courses matching the filter.
func (s *Service) List(ctx context.Context, f ListFilter, page, limit int) (*mongox.Page[domain.Course], error) {
	q := bson.M{}
	if !f.All {
		q["_id"] = bson.M{"$in": f.VisibleIDs}
	}
	if f.Status != "" {
		q["status"] = f.Status
	}
	if f.TermID != "" {
		q["termId"] = f.TermID
	}
	if f.Query != "" {
		q["name"] = bson.M{"$regex": regexp.QuoteMeta(strings.TrimSpace(f.Query)), "$options": "i"}
	}
	return s.courses.FindPage(ctx, q, bson.D{{Key: "createdAt", Value: -1}}, page, limit)
}

// VisibleCourseIDs returns the courses a person may see without org-wide
// rights: courses they (or their children) attend, teach or monitor.
func (s *Service) VisibleCourseIDs(ctx context.Context, userID string) ([]string, error) {
	subjects, err := s.users.Subjects(ctx, userID)
	if err != nil {
		return nil, err
	}
	member, err := s.CourseIDsOf(ctx, subjects)
	if err != nil {
		return nil, err
	}
	teaching, err := s.TeachingCourseIDs(ctx, userID)
	if err != nil {
		return nil, err
	}
	seen := map[string]bool{}
	out := []string{}
	for _, id := range append(member, teaching...) {
		if !seen[id] {
			seen[id] = true
			out = append(out, id)
		}
	}
	return out, nil
}

// names resolves user IDs to display names (an empty map on failure).
func (s *Service) names(ctx context.Context, ids []string) map[string]string {
	m, err := s.users.DisplayNames(ctx, ids)
	if err != nil {
		return map[string]string{}
	}
	return m
}
