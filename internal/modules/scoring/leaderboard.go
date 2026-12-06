package scoring

import (
	"context"
	"sort"
	"time"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo"

	"khajenasir-man/internal/domain"
)

// Ranges accepted by leaderboard and summary queries.
const (
	RangeAll  = "all"
	RangeTerm = "term"
)

// Row is one leaderboard line.
type Row struct {
	Rank      int    `json:"rank"`
	StudentID string `json:"studentId"`
	Name      string `json:"name"`
	Total     int64  `json:"total"`
}

// Summary describes one student's standing relative to the institute.
type Summary struct {
	Range           string  `json:"range"`
	Total           int64   `json:"total"`
	Rank            int     `json:"rank"`
	Students        int     `json:"students"`
	Average         float64 `json:"average"`
	DiffFromAverage float64 `json:"diffFromAverage"`
	CourseAverage   float64 `json:"courseAverage,omitempty"`
}

// timeBounds returns the createdAt bounds of a range (zero values = open).
func (s *Service) timeBounds(ctx context.Context, rng string) (time.Time, time.Time) {
	if rng != RangeTerm {
		return time.Time{}, time.Time{}
	}
	t, err := s.terms.CurrentTerm(ctx)
	if err != nil || t == nil {
		return time.Time{}, time.Time{}
	}
	return t.StartsAt, t.EndsAt
}

// totals sums ledger points per student for the range.
func (s *Service) totals(ctx context.Context, rng string) (map[string]int64, error) {
	match := bson.M{"deletedAt": nil}
	from, to := s.timeBounds(ctx, rng)
	if !from.IsZero() {
		match["createdAt"] = bson.M{"$gte": from, "$lt": to}
	}
	pipe := mongo.Pipeline{
		{{Key: "$match", Value: match}},
		{{Key: "$group", Value: bson.M{"_id": "$studentId", "total": bson.M{"$sum": "$points"}}}},
	}
	var rows []struct {
		ID    string `bson:"_id"`
		Total int64  `bson:"total"`
	}
	if err := s.entries.Aggregate(ctx, pipe, &rows); err != nil {
		return nil, err
	}
	out := make(map[string]int64, len(rows))
	for _, r := range rows {
		out[r.ID] = r.Total
	}
	return out, nil
}

// Leaderboard ranks all active students of the institute (competition
// ranking: equal totals share a rank). Students without points have 0.
func (s *Service) Leaderboard(ctx context.Context, rng string) ([]Row, error) {
	names, err := s.dir.ActiveStudentNames(ctx)
	if err != nil {
		return nil, err
	}
	totals, err := s.totals(ctx, rng)
	if err != nil {
		return nil, err
	}
	rows := make([]Row, 0, len(names))
	for id, name := range names {
		rows = append(rows, Row{StudentID: id, Name: name, Total: totals[id]})
	}
	sort.Slice(rows, func(i, j int) bool {
		if rows[i].Total != rows[j].Total {
			return rows[i].Total > rows[j].Total
		}
		return rows[i].Name < rows[j].Name
	})
	for i := range rows {
		if i > 0 && rows[i].Total == rows[i-1].Total {
			rows[i].Rank = rows[i-1].Rank
		} else {
			rows[i].Rank = i + 1
		}
	}
	return rows, nil
}

// Summarize computes a student's total, rank and distance from the average.
// courseMembers (optional) adds the average of that course's members.
func (s *Service) Summarize(ctx context.Context, studentID, rng string, courseMembers []string) (*Summary, error) {
	rows, err := s.Leaderboard(ctx, rng)
	if err != nil {
		return nil, err
	}
	sum := &Summary{Range: rng, Students: len(rows)}
	var all, course int64
	byID := make(map[string]Row, len(rows))
	for _, r := range rows {
		all += r.Total
		byID[r.StudentID] = r
	}
	if r, ok := byID[studentID]; ok {
		sum.Total, sum.Rank = r.Total, r.Rank
	}
	if len(rows) > 0 {
		sum.Average = float64(all) / float64(len(rows))
	}
	sum.DiffFromAverage = float64(sum.Total) - sum.Average
	counted := 0
	for _, id := range courseMembers {
		if r, ok := byID[id]; ok {
			course += r.Total
			counted++
		}
	}
	if counted > 0 {
		sum.CourseAverage = float64(course) / float64(counted)
	}
	return sum, nil
}

// TotalFor returns a student's all-time total (used by reports).
func (s *Service) TotalFor(ctx context.Context, studentID string) (int64, error) {
	t, err := s.totals(ctx, RangeAll)
	return t[studentID], err
}

// ensureStudent returns a user only when it is a student (helper for handlers).
func (s *Service) ensureStudent(ctx context.Context, id string) (*domain.User, error) {
	return s.dir.Get(ctx, id)
}

// AllTotals returns every student's total points for a range (used by reports).
func (s *Service) AllTotals(ctx context.Context, rng string) (map[string]int64, error) {
	return s.totals(ctx, rng)
}
