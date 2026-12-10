package reports

import (
	"context"
	"sort"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/mongox"
)

// LowAttendance flags a student with a poor recent attendance rate.
type LowAttendance struct {
	StudentID string  `json:"studentId"`
	Name      string  `json:"name"`
	Rate      float64 `json:"rate"`
	Absent    int     `json:"absent"`
	Records   int     `json:"records"`
}

// Institute is the head's operational dashboard (last 30 days).
type Institute struct {
	Users             map[string]int64 `json:"users"`
	ActiveCourses     int64            `json:"activeCourses"`
	TodaySessions     int64            `json:"todaySessions"`
	SessionsByStatus  map[string]int64 `json:"sessionsByStatus30d"`
	AttendanceRate30d float64          `json:"attendanceRate30d"`
	LowAttendance     []LowAttendance  `json:"lowAttendance"`
}

// InstituteDashboard computes the institute-wide statistics.
func (s *Service) InstituteDashboard(ctx context.Context) (*Institute, error) {
	now := timex.Now()
	since := now.AddDate(0, 0, -30)
	out := &Institute{SessionsByStatus: map[string]int64{}}
	var err error
	if out.Users, err = s.d.Users.CountByKind(ctx); err != nil {
		return nil, err
	}
	if out.ActiveCourses, err = s.courses.Count(ctx, bson.M{"status": domain.CourseActive}); err != nil {
		return nil, err
	}
	dayStart := timex.TehranDate(now)
	dayStart, _ = timex.CombineTehran(dayStart, "00:00")
	if out.TodaySessions, err = s.sessions.Count(ctx, bson.M{"startsAt": bson.M{"$gte": dayStart, "$lt": dayStart.Add(24 * time.Hour)}}); err != nil {
		return nil, err
	}
	sess, err := s.sessions.Find(ctx, bson.M{"startsAt": bson.M{"$gte": since, "$lt": now}}, mongox.FindOpts{Limit: 20000})
	if err != nil {
		return nil, err
	}
	for _, x := range sess {
		out.SessionsByStatus[x.Status]++
	}
	return out, s.fillAttendance(ctx, out, since)
}

// fillAttendance adds the overall rate and the low-attendance list.
func (s *Service) fillAttendance(ctx context.Context, out *Institute, since time.Time) error {
	recs, err := s.records.Find(ctx, bson.M{"recordedAt": bson.M{"$gte": since}}, mongox.FindOpts{Limit: 100000})
	if err != nil {
		return err
	}
	type acc struct{ ok, absent, total int }
	per := map[string]*acc{}
	var ok, total int
	for _, r := range recs {
		a := per[r.StudentID]
		if a == nil {
			a = &acc{}
			per[r.StudentID] = a
		}
		a.total++
		total++
		if r.Status == domain.AttAbsent {
			a.absent++
		} else {
			a.ok++
			ok++
		}
	}
	if total > 0 {
		out.AttendanceRate30d = float64(ok) / float64(total)
	}
	names, _ := s.d.Users.ActiveStudentNames(ctx)
	out.LowAttendance = []LowAttendance{}
	for id, a := range per {
		rate := float64(a.ok) / float64(a.total)
		if a.total >= 3 && rate < 0.7 {
			out.LowAttendance = append(out.LowAttendance, LowAttendance{StudentID: id, Name: names[id], Rate: rate, Absent: a.absent, Records: a.total})
		}
	}
	sort.Slice(out.LowAttendance, func(i, j int) bool { return out.LowAttendance[i].Rate < out.LowAttendance[j].Rate })
	if len(out.LowAttendance) > 50 {
		out.LowAttendance = out.LowAttendance[:50]
	}
	return nil
}

// TeacherDashboard lists a teacher's courses with progress and attendance.
type TeacherDashboard struct {
	Courses []CourseSummary `json:"courses"`
}

// CourseSummary is a compact per-course line for the teacher dashboard.
type CourseSummary struct {
	CourseID       string  `json:"courseId"`
	Name           string  `json:"name"`
	Students       int     `json:"students"`
	SessionsTotal  int64   `json:"sessionsTotal"`
	SessionsHeld   int64   `json:"sessionsHeld"`
	AttendanceRate float64 `json:"attendanceRate"`
}

// TeacherDashboardFor summarises the courses a user teaches or monitors.
func (s *Service) TeacherDashboardFor(ctx context.Context, userID string) (*TeacherDashboard, error) {
	ids, err := s.d.Courses.TeachingCourseIDs(ctx, userID)
	if err != nil {
		return nil, err
	}
	out := &TeacherDashboard{Courses: []CourseSummary{}}
	for _, id := range ids {
		c, err := s.d.Courses.Get(ctx, id)
		if err != nil {
			return nil, err
		}
		members, _ := s.d.Courses.MemberIDs(ctx, id)
		total, held, err := s.d.Sessions.CourseSessionCounts(ctx, id)
		if err != nil {
			return nil, err
		}
		st, err := s.d.Attendance.CountByCourse(ctx, id)
		if err != nil {
			return nil, err
		}
		out.Courses = append(out.Courses, CourseSummary{CourseID: id, Name: c.Name, Students: len(members), SessionsTotal: total, SessionsHeld: held, AttendanceRate: st.Rate})
	}
	return out, nil
}
