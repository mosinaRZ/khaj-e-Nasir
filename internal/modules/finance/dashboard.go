package finance

import (
	"context"
	"sort"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/jalali"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/mongox"
)

// MonthPoint aggregates one Jalali month of the ledger.
type MonthPoint struct {
	Year     int   `json:"year"`
	Month    int   `json:"month"`
	Income   int64 `json:"income"`
	Expenses int64 `json:"expenses"`
	Payroll  int64 `json:"payroll"`
	Net      int64 `json:"net"`
}

// Dashboard is the head's financial overview (all amounts in rials).
type Dashboard struct {
	From          time.Time    `json:"from"`
	To            time.Time    `json:"to"`
	Income        int64        `json:"income"`
	Expenses      int64        `json:"expenses"`
	Payroll       int64        `json:"payroll"`
	Net           int64        `json:"net"`
	Receivable    int64        `json:"receivable"`
	OverdueCount  int          `json:"overdueCount"`
	OverdueAmount int64        `json:"overdueAmount"`
	DueSoonAmount int64        `json:"dueSoonAmount"`
	Months        []MonthPoint `json:"months"`
}

// BuildDashboard summarises income, expenses and payroll for [from, to) with
// a per-Jalali-month series, plus receivables, overdue and due-soon amounts.
func (s *Service) BuildDashboard(ctx context.Context, from, to time.Time) (*Dashboard, error) {
	entries, err := s.ledger.Find(ctx, bson.M{"at": bson.M{"$gte": from, "$lt": to}, "kind": bson.M{"$ne": domain.LedgerFee}},
		mongox.FindOpts{Limit: 50000})
	if err != nil {
		return nil, err
	}
	d := &Dashboard{From: from, To: to}
	months := map[[2]int]*MonthPoint{}
	for _, e := range entries {
		jd := jalali.FromTime(e.At)
		key := [2]int{jd.Year, jd.Month}
		mp := months[key]
		if mp == nil {
			mp = &MonthPoint{Year: jd.Year, Month: jd.Month}
			months[key] = mp
		}
		switch e.Kind {
		case domain.LedgerPayment:
			d.Income += e.Amount
			mp.Income += e.Amount
		case domain.LedgerExpense:
			d.Expenses += e.Amount
			mp.Expenses += e.Amount
		case domain.LedgerPayroll:
			d.Payroll += e.Amount
			mp.Payroll += e.Amount
		}
	}
	for _, mp := range months {
		mp.Net = mp.Income - mp.Expenses - mp.Payroll
		d.Months = append(d.Months, *mp)
	}
	sort.Slice(d.Months, func(i, j int) bool {
		if d.Months[i].Year != d.Months[j].Year {
			return d.Months[i].Year < d.Months[j].Year
		}
		return d.Months[i].Month < d.Months[j].Month
	})
	d.Net = d.Income - d.Expenses - d.Payroll
	return d, s.fillReceivables(ctx, d)
}

// fillReceivables adds outstanding, overdue and due-in-30-days amounts.
func (s *Service) fillReceivables(ctx context.Context, d *Dashboard) error {
	items, err := s.Overdue(ctx, 30)
	if err != nil {
		return err
	}
	now := timex.Now()
	for _, it := range items {
		d.Receivable += it.Unpaid
		if it.DueDate.Before(now) {
			d.OverdueCount++
			d.OverdueAmount += it.Unpaid
		} else {
			d.DueSoonAmount += it.Unpaid
		}
	}
	return nil
}
