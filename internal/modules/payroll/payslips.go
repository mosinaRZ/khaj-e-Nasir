package payroll

import (
	"context"
	"fmt"
	"html"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/persian"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// monthNames are the Persian month names.
var monthNames = []string{"فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"}

// Finalize creates immutable payslips for an approved run and writes the
// payroll cash-out to the ledger, all in one transaction.
func (s *Service) Finalize(ctx context.Context, runID, by string) (*domain.PayrollRun, error) {
	run, err := s.mustOpen(ctx, runID, domain.RunApproved)
	if err != nil {
		return nil, err
	}
	lines, err := s.lines.Find(ctx, bson.M{"runId": runID}, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: 1}}})
	if err != nil {
		return nil, err
	}
	groups := map[string][]domain.PayrollLine{}
	for _, l := range lines {
		if l.Decision == domain.DecApproved || l.Decision == domain.DecEdited {
			groups[l.StaffID] = append(groups[l.StaffID], l)
		}
	}
	now := timex.Now()
	err = s.client.WithTx(ctx, func(ctx context.Context) error {
		for staffID, eff := range groups {
			if err := s.issuePayslip(ctx, run, staffID, eff, now, by); err != nil {
				return err
			}
		}
		return s.runs.Update(ctx, runID, bson.M{"status": domain.RunFinalized, "finalizedAt": now, "decidedBy": by})
	})
	if err != nil {
		return nil, err
	}
	return s.runs.Get(ctx, runID)
}

// issuePayslip stores one payslip and its ledger line.
func (s *Service) issuePayslip(ctx context.Context, run *domain.PayrollRun, staffID string, eff []domain.PayrollLine, now time.Time, by string) error {
	n, err := mongox.NextSeq(ctx, s.client.DB, "payslip")
	if err != nil {
		return err
	}
	gross, ded := Totals(eff)
	p := &domain.Payslip{RunID: run.ID, StaffID: staffID, Number: fmt.Sprintf("P-%06d", n), Year: run.Year, Month: run.Month,
		Lines: eff, Gross: gross, Deductions: ded, Net: gross - ded, FinalizedAt: now}
	p.CreatedBy = by
	if err := s.payslips.Insert(ctx, p); err != nil {
		return err
	}
	if p.Net > 0 {
		return s.ledger.RecordPayrollLedger(ctx, staffID, p.ID, p.Net, now, p.Number)
	}
	return nil
}

// MarkPaid records that a payslip was paid out (outside the app).
func (s *Service) MarkPaid(ctx context.Context, id, note string) (*domain.Payslip, error) {
	p, err := s.payslips.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if p.PaidAt != nil {
		return nil, apperr.Conflict("the payslip is already marked as paid")
	}
	if err := s.payslips.Update(ctx, id, bson.M{"paidAt": timex.Now(), "paidNote": strings.TrimSpace(note)}); err != nil {
		return nil, err
	}
	return s.payslips.Get(ctx, id)
}

// GetPayslip returns one payslip.
func (s *Service) GetPayslip(ctx context.Context, id string) (*domain.Payslip, error) {
	return s.payslips.Get(ctx, id)
}

// PayslipsOf returns a staff member's payslips, newest first.
func (s *Service) PayslipsOf(ctx context.Context, staffID string) ([]domain.Payslip, error) {
	return s.payslips.Find(ctx, bson.M{"staffId": staffID}, mongox.FindOpts{Sort: bson.D{{Key: "year", Value: -1}, {Key: "month", Value: -1}}, Limit: 120})
}

// PayslipHTML renders a printable RTL payslip with Jalali month and Persian digits.
func (s *Service) PayslipHTML(ctx context.Context, p *domain.Payslip) (string, error) {
	names, err := s.dir.DisplayNames(ctx, []string{p.StaffID})
	if err != nil {
		return "", err
	}
	month := ""
	if p.Month >= 1 && p.Month <= 12 {
		month = monthNames[p.Month-1]
	}
	var b strings.Builder
	b.WriteString(`<!doctype html><html lang="fa" dir="rtl"><head><meta charset="utf-8"><title>فیش حقوقی</title>`)
	b.WriteString(`<style>body{font-family:Tahoma,sans-serif;max-width:640px;margin:24px auto}table{width:100%;border-collapse:collapse}td,th{padding:6px;border-bottom:1px solid #ddd;text-align:right}</style></head><body>`)
	fmt.Fprintf(&b, "<h2>فیش حقوقی - آموزشگاه خواجه نصیر</h2><p>شماره: %s<br>نام: %s<br>دوره: %s %s</p>",
		persian.Digits(p.Number), html.EscapeString(names[p.StaffID]), month, persian.Digits(fmt.Sprint(p.Year)))
	b.WriteString("<table><tr><th>شرح</th><th>مبلغ (ریال)</th></tr>")
	for _, l := range p.Lines {
		fmt.Fprintf(&b, "<tr><td>%s</td><td>%s</td></tr>", html.EscapeString(l.Reason), persian.Money(l.Amount))
	}
	fmt.Fprintf(&b, "</table><p>جمع پرداختی‌ها: %s<br>کسورات: %s<br><b>خالص پرداختی: %s ریال</b></p></body></html>",
		persian.Money(p.Gross), persian.Money(p.Deductions), persian.Money(p.Net))
	return b.String(), nil
}
