package reports

import (
	"context"
	"sort"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/attendance"
	"khajenasir-man/internal/modules/grading"
	"khajenasir-man/internal/modules/scoring"
)

// StudentRow is one student's line in a course report.
type StudentRow struct {
	StudentID      string  `json:"studentId"`
	Name           string  `json:"name"`
	Present        int     `json:"present"`
	Late           int     `json:"late"`
	Absent         int     `json:"absent"`
	AttendanceRate float64 `json:"attendanceRate"`
	GradesAverage  float64 `json:"gradesAverage"`
	Score          int64   `json:"score"`
}

// CourseReport is the statistics of one course.
type CourseReport struct {
	Course        domain.Course     `json:"course"`
	SessionsTotal int64             `json:"sessionsTotal"`
	SessionsHeld  int64             `json:"sessionsHeld"`
	Attendance    *attendance.Stats `json:"attendance"`
	AverageGrade  float64           `json:"averageGrade"`
	Students      []StudentRow      `json:"students"`
}

// CourseReportFor builds the per-student statistics of a course.
func (s *Service) CourseReportFor(ctx context.Context, courseID string) (*CourseReport, error) {
	c, err := s.d.Courses.Get(ctx, courseID)
	if err != nil {
		return nil, err
	}
	rep := &CourseReport{Course: *c}
	if rep.SessionsTotal, rep.SessionsHeld, err = s.d.Sessions.CourseSessionCounts(ctx, courseID); err != nil {
		return nil, err
	}
	if rep.Attendance, err = s.d.Attendance.CountByCourse(ctx, courseID); err != nil {
		return nil, err
	}
	members, err := s.d.Courses.MemberIDs(ctx, courseID)
	if err != nil {
		return nil, err
	}
	names, err := s.d.Users.DisplayNames(ctx, members)
	if err != nil {
		return nil, err
	}
	rows := make(map[string]*StudentRow, len(members))
	for _, id := range members {
		rows[id] = &StudentRow{StudentID: id, Name: names[id]}
	}
	recs, err := s.attendanceOf(ctx, courseID)
	if err != nil {
		return nil, err
	}
	for _, r := range recs {
		row := rows[r.StudentID]
		if row == nil {
			continue
		}
		switch r.Status {
		case domain.AttPresent:
			row.Present++
		case domain.AttLate:
			row.Late++
		case domain.AttAbsent:
			row.Absent++
		}
	}
	grades, err := s.d.Grading.ListCourseGrades(ctx, courseID, nil)
	if err != nil {
		return nil, err
	}
	rep.AverageGrade = grading.Average(grades)
	byStudent := map[string][]domain.GradeEntry{}
	for _, g := range grades {
		byStudent[g.StudentID] = append(byStudent[g.StudentID], g)
	}
	totals, err := s.d.Scoring.AllTotals(ctx, scoring.RangeAll)
	if err != nil {
		return nil, err
	}
	for id, row := range rows {
		if n := row.Present + row.Late + row.Absent; n > 0 {
			row.AttendanceRate = float64(row.Present+row.Late) / float64(n)
		}
		row.GradesAverage = grading.Average(byStudent[id])
		row.Score = totals[id]
		rep.Students = append(rep.Students, *row)
	}
	sort.Slice(rep.Students, func(i, j int) bool { return rep.Students[i].Name < rep.Students[j].Name })
	return rep, nil
}
