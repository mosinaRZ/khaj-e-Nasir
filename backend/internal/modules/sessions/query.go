package sessions

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/mongox"
)

// ListFilter narrows a course's session list.
type ListFilter struct {
	From   time.Time
	To     time.Time
	Status string
}

// ListByCourse returns a course's sessions ordered by start time.
func (s *Service) ListByCourse(ctx context.Context, courseID string, f ListFilter) ([]domain.Session, error) {
	q := bson.M{"courseId": courseID}
	if !f.From.IsZero() || !f.To.IsZero() {
		r := bson.M{}
		if !f.From.IsZero() {
			r["$gte"] = f.From
		}
		if !f.To.IsZero() {
			r["$lt"] = f.To
		}
		q["startsAt"] = r
	}
	if f.Status != "" {
		q["status"] = f.Status
	}
	return s.store.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "startsAt", Value: 1}}, Limit: 1000})
}

// Between returns sessions of the given courses within [from, to) ordered by start.
func (s *Service) Between(ctx context.Context, courseIDs []string, from, to time.Time) ([]domain.Session, error) {
	if len(courseIDs) == 0 {
		return []domain.Session{}, nil
	}
	return s.store.Find(ctx, bson.M{"courseId": bson.M{"$in": courseIDs}, "startsAt": bson.M{"$gte": from, "$lt": to}},
		mongox.FindOpts{Sort: bson.D{{Key: "startsAt", Value: 1}}, Limit: 2000})
}

// TeacherSessions returns sessions taught by a teacher within [from, to).
func (s *Service) TeacherSessions(ctx context.Context, teacherID string, from, to time.Time) ([]domain.Session, error) {
	return s.store.Find(ctx, bson.M{"teacherId": teacherID, "startsAt": bson.M{"$gte": from, "$lt": to}},
		mongox.FindOpts{Sort: bson.D{{Key: "startsAt", Value: 1}}, Limit: 2000})
}

// CourseSessionCounts returns total and held session counts of a course
// (regular sessions only, makeups excluded).
func (s *Service) CourseSessionCounts(ctx context.Context, courseID string) (total, held int64, err error) {
	base := bson.M{"courseId": courseID, "isMakeup": false, "status": bson.M{"$nin": []string{domain.SessionCancelled}}}
	if total, err = s.store.Count(ctx, base); err != nil {
		return 0, 0, err
	}
	held, err = s.store.Count(ctx, bson.M{"courseId": courseID, "status": domain.SessionHeld})
	return total, held, err
}

// LastSessionEnd returns the end time of the course's last non-cancelled session.
func (s *Service) LastSessionEnd(ctx context.Context, courseID string) (time.Time, bool, error) {
	list, err := s.store.Find(ctx, bson.M{"courseId": courseID, "status": bson.M{"$ne": domain.SessionCancelled}},
		mongox.FindOpts{Sort: bson.D{{Key: "endsAt", Value: -1}}, Limit: 1})
	if err != nil || len(list) == 0 {
		return time.Time{}, false, err
	}
	return list[0].EndsAt, true, nil
}
