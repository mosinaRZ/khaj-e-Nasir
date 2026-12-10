// Package courses manages courses, their weekly schedule patterns and
// student enrollment. Teachers and monitors receive course-scoped roles
// automatically.
package courses

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/scheduling"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// UserDirectory is the subset of the users module needed here.
type UserDirectory interface {
	Get(ctx context.Context, id string) (*domain.User, error)
	DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
	Subjects(ctx context.Context, userID string) ([]string, error)
}

// RoleAssigner grants and removes course-scoped roles (implemented by rbac).
type RoleAssigner interface {
	EnsureAssignment(ctx context.Context, userID, roleKey, kind, scopeID, by string) error
	RemoveAssignments(ctx context.Context, userID, roleKey, kind, scopeID string) error
}

// SlotLister lists a course's upcoming session slots (implemented by sessions).
type SlotLister interface {
	FutureSlots(ctx context.Context, courseID string) ([]scheduling.Slot, error)
}

// Service implements course business logic.
type Service struct {
	courses  *mongox.Store[domain.Course]
	patterns *mongox.Store[domain.SchedulePattern]
	enrs     *mongox.Store[domain.Enrollment]
	users    UserDirectory
	roles    RoleAssigner
	checker  *scheduling.Checker
	slots    SlotLister
}

// NewService creates the courses service.
func NewService(c *mongox.Client, users UserDirectory, roles RoleAssigner, checker *scheduling.Checker) *Service {
	return &Service{
		courses:  mongox.NewStore[domain.Course](c.DB, domain.ColCourses),
		patterns: mongox.NewStore[domain.SchedulePattern](c.DB, domain.ColPatterns),
		enrs:     mongox.NewStore[domain.Enrollment](c.DB, domain.ColEnrollments),
		users:    users, roles: roles, checker: checker,
	}
}

// SetSlotLister wires the session slot lookup (after construction).
func (s *Service) SetSlotLister(l SlotLister) { s.slots = l }

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.courses.Col(), mongox.Idx("termId", "status"), mongox.Idx("teacherIds"), mongox.Idx("name")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.patterns.Col(), mongox.Idx("courseId")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.enrs.Col(), mongox.Unique("courseId", "studentId"), mongox.Idx("studentId", "status"))
}

// CourseInput is the payload to create a course.
type CourseInput struct {
	Name          string   `json:"name"`
	Titles        []string `json:"titles"`
	TermID        string   `json:"termId"`
	TeacherIDs    []string `json:"teacherIds"`
	Description   string   `json:"description"`
	Routine       string   `json:"routine"`
	DefaultRoomID string   `json:"defaultRoomId"`
	Capacity      int      `json:"capacity"`
	DefaultFee    int64    `json:"defaultFee"`
}

// Create validates and stores a course and assigns the teacher roles.
func (s *Service) Create(ctx context.Context, in CourseInput, by string) (*domain.Course, error) {
	if strings.TrimSpace(in.Name) == "" || in.Capacity < 0 || in.DefaultFee < 0 {
		return nil, apperr.Validation("name is required; capacity and defaultFee cannot be negative")
	}
	teachers, err := s.validateStaff(ctx, in.TeacherIDs)
	if err != nil {
		return nil, err
	}
	c := &domain.Course{Name: strings.TrimSpace(in.Name), Titles: in.Titles, TermID: in.TermID, TeacherIDs: teachers,
		MonitorIDs: []string{}, Description: in.Description, Routine: in.Routine, DefaultRoomID: in.DefaultRoomID,
		Capacity: in.Capacity, Status: domain.CourseActive, DefaultFee: in.DefaultFee}
	c.CreatedBy = by
	if err := s.courses.Insert(ctx, c); err != nil {
		return nil, err
	}
	for _, t := range teachers {
		if err := s.roles.EnsureAssignment(ctx, t, domain.RoleTeacher, domain.ScopeCourse, c.ID, by); err != nil {
			return nil, err
		}
	}
	return c, nil
}

// validateStaff checks that every ID is an active staff user (deduplicated).
func (s *Service) validateStaff(ctx context.Context, ids []string) ([]string, error) {
	seen := map[string]bool{}
	out := []string{}
	for _, id := range ids {
		if seen[id] {
			continue
		}
		seen[id] = true
		u, err := s.users.Get(ctx, id)
		if err != nil {
			return nil, err
		}
		if u.Kind != domain.KindStaff || u.Status == domain.UserInactive {
			return nil, apperr.Validation("teacher " + id + " must be an active staff user")
		}
		out = append(out, id)
	}
	return out, nil
}

// Get returns one course.
func (s *Service) Get(ctx context.Context, id string) (*domain.Course, error) {
	return s.courses.Get(ctx, id)
}

// Update applies a partial update to a course.
func (s *Service) Update(ctx context.Context, id string, set bson.M) (*domain.Course, error) {
	if err := s.courses.Update(ctx, id, set); err != nil {
		return nil, err
	}
	return s.courses.Get(ctx, id)
}

// Archive marks a course as archived.
func (s *Service) Archive(ctx context.Context, id string) error {
	return s.courses.Update(ctx, id, bson.M{"status": domain.CourseArchived})
}

// SetTeachers replaces the teacher list and syncs course-scoped roles.
func (s *Service) SetTeachers(ctx context.Context, courseID string, ids []string, by string) (*domain.Course, error) {
	c, err := s.courses.Get(ctx, courseID)
	if err != nil {
		return nil, err
	}
	teachers, err := s.validateStaff(ctx, ids)
	if err != nil {
		return nil, err
	}
	if err := s.syncRoles(ctx, c.TeacherIDs, teachers, domain.RoleTeacher, courseID, by); err != nil {
		return nil, err
	}
	return s.Update(ctx, courseID, bson.M{"teacherIds": teachers})
}

// syncRoles grants the role to added users and revokes it from removed ones.
func (s *Service) syncRoles(ctx context.Context, oldIDs, newIDs []string, role, courseID, by string) error {
	oldSet, newSet := toSet(oldIDs), toSet(newIDs)
	for id := range newSet {
		if !oldSet[id] {
			if err := s.roles.EnsureAssignment(ctx, id, role, domain.ScopeCourse, courseID, by); err != nil {
				return err
			}
		}
	}
	for id := range oldSet {
		if !newSet[id] {
			if err := s.roles.RemoveAssignments(ctx, id, role, domain.ScopeCourse, courseID); err != nil {
				return err
			}
		}
	}
	return nil
}

// toSet converts a slice into a set.
func toSet(in []string) map[string]bool {
	m := make(map[string]bool, len(in))
	for _, v := range in {
		m[v] = true
	}
	return m
}

// SetMonitors replaces the class monitors; each must be an enrolled student.
func (s *Service) SetMonitors(ctx context.Context, courseID string, ids []string, by string) (*domain.Course, error) {
	c, err := s.courses.Get(ctx, courseID)
	if err != nil {
		return nil, err
	}
	for _, id := range ids {
		if !s.IsMember(ctx, courseID, id) {
			return nil, apperr.Validation("monitor " + id + " must be an enrolled student of the course")
		}
	}
	if err := s.syncRoles(ctx, c.MonitorIDs, ids, domain.RoleMonitor, courseID, by); err != nil {
		return nil, err
	}
	return s.Update(ctx, courseID, bson.M{"monitorIds": nonNilStrings(ids)})
}

// nonNilStrings returns an empty slice instead of nil (stored as [] not null).
func nonNilStrings(in []string) []string {
	if in == nil {
		return []string{}
	}
	return in
}
