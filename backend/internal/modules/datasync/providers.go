package datasync

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/mongox"
)

// ScopeDeps are the collaborators needed to scope collections per user.
type ScopeDeps struct {
	Authz   authctx.Authorizer
	Courses interface {
		VisibleCourseIDs(ctx context.Context, userID string) ([]string, error)
		TeachingCourseIDs(ctx context.Context, userID string) ([]string, error)
	}
	Users interface {
		Subjects(ctx context.Context, userID string) ([]string, error)
	}
}

// uid returns the principal's user ID from the context.
func uid(ctx context.Context) string {
	p, _ := authctx.PrincipalFrom(ctx)
	return p.UserID
}

// orgOr returns no restriction for holders of perm at organisation level,
// otherwise the filter built by build.
func orgOr(d ScopeDeps, perm string, build func(ctx context.Context, userID string) (bson.M, error)) ScopeFunc {
	return func(ctx context.Context, p authctx.Principal) (bson.M, error) {
		if httpx.Allowed(ctx, d.Authz, perm, authctx.Org()) {
			return nil, nil
		}
		return build(ctx, p.UserID)
	}
}

// byCourse restricts a collection to the user's visible courses.
func byCourse(d ScopeDeps, perm string) ScopeFunc {
	return orgOr(d, perm, func(ctx context.Context, userID string) (bson.M, error) {
		ids, err := d.Courses.VisibleCourseIDs(ctx, userID)
		return bson.M{"courseId": bson.M{"$in": ids}}, err
	})
}

// byStudentOrTeaching restricts to the user's (and children's) own records and
// to records of courses the user teaches or monitors.
func byStudentOrTeaching(d ScopeDeps, perm string) ScopeFunc {
	return orgOr(d, perm, func(ctx context.Context, userID string) (bson.M, error) {
		subjects, err := d.Users.Subjects(ctx, userID)
		if err != nil {
			return nil, err
		}
		teaching, err := d.Courses.TeachingCourseIDs(ctx, userID)
		if err != nil {
			return nil, err
		}
		return bson.M{"$or": []bson.M{{"studentId": bson.M{"$in": subjects}}, {"courseId": bson.M{"$in": teaching}}}}, nil
	})
}

// RegisterDefaults registers the pull providers of all syncable collections.
func RegisterDefaults(s *Service, c *mongox.Client, d ScopeDeps) {
	col := func(name string) *mongoCol { return c.DB.Collection(name) }
	s.Register(NewStoreProvider[domain.Course]("courses", col(domain.ColCourses), orgOr(d, domain.PermCoursesView,
		func(ctx context.Context, userID string) (bson.M, error) {
			ids, err := d.Courses.VisibleCourseIDs(ctx, userID)
			return bson.M{"_id": bson.M{"$in": ids}}, err
		})))
	s.Register(NewStoreProvider[domain.Session]("sessions", col(domain.ColSessions), byCourse(d, domain.PermCoursesView)))
	s.Register(NewStoreProvider[domain.Assignment]("assignments", col(domain.ColAssignments), byCourse(d, domain.PermAssignmentsView)))
	s.Register(NewStoreProvider[domain.ExamEvent]("exams", col(domain.ColExams), byCourse(d, domain.PermExamsView)))
	s.Register(NewStoreProvider[domain.Attendance]("attendance", col(domain.ColAttendance), byStudentOrTeaching(d, domain.PermAttendanceView)))
	s.Register(NewStoreProvider[domain.AbsenceNotice]("absence_notices", col(domain.ColAbsenceNotices), byStudentOrTeaching(d, domain.PermAbsenceNotices)))
	s.Register(NewStoreProvider[domain.GradeEntry]("grades", col(domain.ColGrades), byStudentOrTeaching(d, domain.PermGradesView)))
	s.Register(NewStoreProvider[domain.ScoreEntry]("scores", col(domain.ColScores), orgOr(d, domain.PermScoresView,
		func(ctx context.Context, userID string) (bson.M, error) {
			subjects, err := d.Users.Subjects(ctx, userID)
			return bson.M{"studentId": bson.M{"$in": subjects}}, err
		})))
	s.Register(NewStoreProvider[domain.Announcement]("announcements", col(domain.ColAnnouncements), orgOr(d, domain.PermAnnouncements,
		func(ctx context.Context, userID string) (bson.M, error) {
			ids, err := d.Courses.VisibleCourseIDs(ctx, userID)
			return bson.M{"$or": []bson.M{{"scopeKind": domain.ScopeOrg}, {"scopeKind": domain.ScopeCourse, "courseId": bson.M{"$in": ids}}}}, err
		})))
	s.Register(NewStoreProvider[domain.Holiday]("holidays", col(domain.ColHolidays), nil))
	s.Register(NewStoreProvider[domain.Room]("rooms", col(domain.ColRooms), nil))
	s.Register(NewStoreProvider[domain.Term]("terms", col(domain.ColTerms), nil))
	s.Register(NewStoreProvider[domain.Notification]("notifications", col(domain.ColNotifications),
		func(ctx context.Context, p authctx.Principal) (bson.M, error) { return bson.M{"userId": p.UserID}, nil }))
	s.Register(NewStoreProvider[domain.Conversation]("conversations", col(domain.ColConversations),
		func(ctx context.Context, p authctx.Principal) (bson.M, error) { return bson.M{"participantIds": p.UserID}, nil }))
	registerMessages(s, c)
}

// registerMessages syncs only messages of conversations the user is part of.
func registerMessages(s *Service, c *mongox.Client) {
	convs := mongox.NewStore[domain.Conversation](c.DB, domain.ColConversations)
	s.Register(NewStoreProvider[domain.Message]("messages", c.DB.Collection(domain.ColMessages),
		func(ctx context.Context, p authctx.Principal) (bson.M, error) {
			list, err := convs.Find(ctx, bson.M{"participantIds": p.UserID}, mongox.FindOpts{Limit: 2000, Projection: bson.M{"_id": 1}})
			if err != nil {
				return nil, err
			}
			ids := make([]string, 0, len(list))
			for _, x := range list {
				ids = append(ids, x.ID)
			}
			return bson.M{"conversationId": bson.M{"$in": ids}}, nil
		}))
}
