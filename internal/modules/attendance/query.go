package attendance

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/mongox"
)

// RosterRow is one course member with their attendance (nil if not recorded).
type RosterRow struct {
	StudentID  string              `json:"studentId"`
	Name       string              `json:"name"`
	Attendance *domain.Attendance  `json:"attendance"`
	Notice     bool                `json:"absenceNotice"`
}

// Roster returns every course member with the session's attendance state, so
// the client can render the whole class list in one request.
func (s *Service) Roster(ctx context.Context, sessionID string) ([]RosterRow, error) {
	sess, err := s.deps.Sessions.Get(ctx, sessionID)
	if err != nil {
		return nil, err
	}
	members, err := s.deps.Courses.MemberIDs(ctx, sess.CourseID)
	if err != nil {
		return nil, err
	}
	recs, err := s.records.Find(ctx, bson.M{"sessionId": sessionID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	notices, err := s.notices.Find(ctx, bson.M{"sessionId": sessionID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	names, err := s.deps.Directory.DisplayNames(ctx, members)
	if err != nil {
		return nil, err
	}
	byStudent := make(map[string]domain.Attendance, len(recs))
	for _, r := range recs {
		byStudent[r.StudentID] = r
	}
	hasNotice := make(map[string]bool, len(notices))
	for _, n := range notices {
		hasNotice[n.StudentID] = true
	}
	rows := make([]RosterRow, 0, len(members))
	for _, id := range members {
		row := RosterRow{StudentID: id, Name: names[id], Notice: hasNotice[id]}
		if r, ok := byStudent[id]; ok {
			rec := r
			row.Attendance = &rec
		}
		rows = append(rows, row)
	}
	return rows, nil
}

// Stats summarises a student's attendance.
type Stats struct {
	Total   int     `json:"total"`
	Present int     `json:"present"`
	Late    int     `json:"late"`
	Absent  int     `json:"absent"`
	Excused int     `json:"excused"`
	Rate    float64 `json:"attendanceRate"` // (present+late)/total, 0..1
}

// StudentStats counts a student's records (optionally for one course).
func (s *Service) StudentStats(ctx context.Context, studentID, courseID string) (*Stats, []domain.Attendance, error) {
	q := bson.M{"studentId": studentID}
	if courseID != "" {
		q["courseId"] = courseID
	}
	recs, err := s.records.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "recordedAt", Value: -1}}, Limit: 500})
	if err != nil {
		return nil, nil, err
	}
	st := &Stats{Total: len(recs)}
	for _, r := range recs {
		switch r.Status {
		case domain.AttPresent:
			st.Present++
		case domain.AttLate:
			st.Late++
		case domain.AttAbsent:
			st.Absent++
			if r.Excused {
				st.Excused++
			}
		}
	}
	if st.Total > 0 {
		st.Rate = float64(st.Present+st.Late) / float64(st.Total)
	}
	return st, recs, nil
}

// RecordsForSessions returns attendance records of the given sessions (for sync and reports).
func (s *Service) RecordsForSessions(ctx context.Context, sessionIDs []string) ([]domain.Attendance, error) {
	return s.records.Find(ctx, bson.M{"sessionId": bson.M{"$in": sessionIDs}}, mongox.FindOpts{})
}

// CountByCourse returns present/late/absent counts for a whole course.
func (s *Service) CountByCourse(ctx context.Context, courseID string) (*Stats, error) {
	recs, err := s.records.Find(ctx, bson.M{"courseId": courseID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	st := &Stats{Total: len(recs)}
	for _, r := range recs {
		switch r.Status {
		case domain.AttPresent:
			st.Present++
		case domain.AttLate:
			st.Late++
		case domain.AttAbsent:
			st.Absent++
		}
	}
	if st.Total > 0 {
		st.Rate = float64(st.Present+st.Late) / float64(st.Total)
	}
	return st, nil
}
