package courses

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/scheduling"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// MemberResult reports the outcome of adding students to a course.
type MemberResult struct {
	Added     []string                `json:"added"`
	Skipped   []string                `json:"skipped"`
	Conflicts []scheduling.Conflict   `json:"conflicts,omitempty"`
}

// CheckMembers previews student schedule conflicts for adding students.
func (s *Service) CheckMembers(ctx context.Context, courseID string, studentIDs []string) ([]scheduling.Conflict, error) {
	if s.slots == nil {
		return []scheduling.Conflict{}, nil
	}
	slots, err := s.slots.FutureSlots(ctx, courseID)
	if err != nil {
		return nil, err
	}
	var out []scheduling.Conflict
	for _, id := range studentIDs {
		got, err := s.checker.StudentConflicts(ctx, id, courseID, slots)
		if err != nil {
			return nil, err
		}
		out = append(out, got...)
	}
	return out, nil
}

// AddMembers enrolls students. Student schedule conflicts produce a
// 409 "schedule_conflict" unless force is true (a warning, not a hard block).
func (s *Service) AddMembers(ctx context.Context, courseID string, studentIDs []string, force bool, by string) (*MemberResult, error) {
	c, err := s.courses.Get(ctx, courseID)
	if err != nil {
		return nil, err
	}
	if c.Status == domain.CourseArchived {
		return nil, apperr.Conflict("the course is archived")
	}
	res := &MemberResult{Added: []string{}, Skipped: []string{}}
	todo := []string{}
	for _, id := range studentIDs {
		u, err := s.users.Get(ctx, id)
		if err != nil {
			return nil, err
		}
		if u.Kind != domain.KindStudent {
			return nil, apperr.Validation("user " + id + " is not a student")
		}
		if s.IsMember(ctx, courseID, id) {
			res.Skipped = append(res.Skipped, id)
			continue
		}
		todo = append(todo, id)
	}
	if c.Capacity > 0 {
		n, err := s.enrs.Count(ctx, bson.M{"courseId": courseID, "status": domain.EnrollActive})
		if err != nil {
			return nil, err
		}
		if int(n)+len(todo) > c.Capacity {
			return nil, apperr.Conflict("course capacity exceeded").WithCode("capacity_exceeded")
		}
	}
	conflicts, err := s.CheckMembers(ctx, courseID, todo)
	if err != nil {
		return nil, err
	}
	if len(conflicts) > 0 && !force {
		return nil, apperr.Conflict("some students have overlapping classes; resend with force=true to confirm").
			WithCode("schedule_conflict").WithDetails(conflicts)
	}
	res.Conflicts = conflicts
	for _, id := range todo {
		if err := s.enroll(ctx, courseID, id, by); err != nil {
			return nil, err
		}
		res.Added = append(res.Added, id)
	}
	return res, nil
}

// enroll creates or re-activates an enrollment.
func (s *Service) enroll(ctx context.Context, courseID, studentID, by string) error {
	cur, err := s.enrs.FindOneOrNil(ctx, bson.M{"courseId": courseID, "studentId": studentID})
	if err != nil {
		return err
	}
	if cur != nil {
		return s.enrs.Update(ctx, cur.ID, bson.M{"status": domain.EnrollActive})
	}
	e := &domain.Enrollment{CourseID: courseID, StudentID: studentID, Status: domain.EnrollActive}
	e.CreatedBy = by
	return s.enrs.Insert(ctx, e)
}

// RemoveMember withdraws a student (history is kept) and drops the monitor role.
func (s *Service) RemoveMember(ctx context.Context, courseID, studentID string) error {
	e, err := s.enrs.FindOne(ctx, bson.M{"courseId": courseID, "studentId": studentID})
	if err != nil {
		return err
	}
	if err := s.enrs.Update(ctx, e.ID, bson.M{"status": domain.EnrollWithdrawn}); err != nil {
		return err
	}
	c, err := s.courses.Get(ctx, courseID)
	if err != nil {
		return err
	}
	for _, m := range c.MonitorIDs {
		if m == studentID {
			rest := []string{}
			for _, x := range c.MonitorIDs {
				if x != studentID {
					rest = append(rest, x)
				}
			}
			if err := s.roles.RemoveAssignments(ctx, studentID, domain.RoleMonitor, domain.ScopeCourse, courseID); err != nil {
				return err
			}
			return s.courses.Update(ctx, courseID, bson.M{"monitorIds": rest})
		}
	}
	return nil
}

// MemberIDs returns the active student IDs of a course.
func (s *Service) MemberIDs(ctx context.Context, courseID string) ([]string, error) {
	list, err := s.enrs.Find(ctx, bson.M{"courseId": courseID, "status": domain.EnrollActive}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	ids := make([]string, 0, len(list))
	for _, e := range list {
		ids = append(ids, e.StudentID)
	}
	return ids, nil
}

// IsMember reports whether the person is an active member of the course.
func (s *Service) IsMember(ctx context.Context, courseID, personID string) bool {
	ok, err := s.enrs.Exists(ctx, bson.M{"courseId": courseID, "studentId": personID, "status": domain.EnrollActive})
	return err == nil && ok
}

// CourseIDsOf returns the courses in which any of the persons is an active member.
func (s *Service) CourseIDsOf(ctx context.Context, personIDs []string) ([]string, error) {
	list, err := s.enrs.Find(ctx, bson.M{"studentId": bson.M{"$in": personIDs}, "status": domain.EnrollActive}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	seen := map[string]bool{}
	out := []string{}
	for _, e := range list {
		if !seen[e.CourseID] {
			seen[e.CourseID] = true
			out = append(out, e.CourseID)
		}
	}
	return out, nil
}

// TeachingCourseIDs returns the courses a user teaches or monitors.
func (s *Service) TeachingCourseIDs(ctx context.Context, userID string) ([]string, error) {
	list, err := s.courses.Find(ctx, bson.M{"$or": []bson.M{{"teacherIds": userID}, {"monitorIds": userID}}}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	out := make([]string, 0, len(list))
	for _, c := range list {
		out = append(out, c.ID)
	}
	return out, nil
}

// Members returns the active enrollments of a course.
func (s *Service) Members(ctx context.Context, courseID string) ([]domain.Enrollment, error) {
	return s.enrs.Find(ctx, bson.M{"courseId": courseID, "status": domain.EnrollActive}, mongox.FindOpts{})
}
