package reports

import (
	"context"
	"encoding/csv"
	"fmt"
	"io"
	"time"

	"khajenasir-man/internal/pkg/jalali"
)

// bom makes Excel open UTF-8 (Persian) CSV files correctly.
const bom = "\ufeff"

// WriteCourseCSV writes the per-student course report as CSV.
func (s *Service) WriteCourseCSV(ctx context.Context, w io.Writer, courseID string) error {
	rep, err := s.CourseReportFor(ctx, courseID)
	if err != nil {
		return err
	}
	if _, err := io.WriteString(w, bom); err != nil {
		return err
	}
	cw := csv.NewWriter(w)
	_ = cw.Write([]string{"نام", "حاضر", "تاخیر", "غایب", "درصد حضور", "میانگین نمرات (از ۲۰)", "امتیاز"})
	for _, r := range rep.Students {
		_ = cw.Write([]string{r.Name, fmt.Sprint(r.Present), fmt.Sprint(r.Late), fmt.Sprint(r.Absent),
			fmt.Sprintf("%.1f", r.AttendanceRate*100), fmt.Sprintf("%.2f", r.GradesAverage), fmt.Sprint(r.Score)})
	}
	cw.Flush()
	return cw.Error()
}

// WriteLeaderboardCSV writes the institute leaderboard as CSV.
func (s *Service) WriteLeaderboardCSV(ctx context.Context, w io.Writer, rng string) error {
	rows, err := s.d.Scoring.Leaderboard(ctx, rng)
	if err != nil {
		return err
	}
	if _, err := io.WriteString(w, bom); err != nil {
		return err
	}
	cw := csv.NewWriter(w)
	_ = cw.Write([]string{"رتبه", "نام", "مجموع امتیاز"})
	for _, r := range rows {
		_ = cw.Write([]string{fmt.Sprint(r.Rank), r.Name, fmt.Sprint(r.Total)})
	}
	cw.Flush()
	return cw.Error()
}

// WritePaymentsCSV writes recorded payments of a period as CSV.
func (s *Service) WritePaymentsCSV(ctx context.Context, w io.Writer, from, to time.Time) error {
	page, err := s.d.Finance.ListPayments(ctx, "", from, to, 1, 200)
	if err != nil {
		return err
	}
	if _, err := io.WriteString(w, bom); err != nil {
		return err
	}
	ids := make([]string, 0, len(page.Items))
	for _, p := range page.Items {
		ids = append(ids, p.StudentID)
	}
	names, _ := s.d.Users.DisplayNames(ctx, ids)
	cw := csv.NewWriter(w)
	_ = cw.Write([]string{"شماره رسید", "تاریخ (جلالی)", "دانش‌آموز", "مبلغ (ریال)", "روش", "شماره پیگیری"})
	for _, p := range page.Items {
		_ = cw.Write([]string{p.ReceiptNo, jalali.FromTime(p.PaidAt).String(), names[p.StudentID], fmt.Sprint(p.Amount), p.Method, p.Reference})
	}
	cw.Flush()
	return cw.Error()
}
