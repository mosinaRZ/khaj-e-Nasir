package finance

import (
	"context"
	"sort"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/mongox"
)

// Installment states.
const (
	InstPaid     = "paid"
	InstPartial  = "partial"
	InstOverdue  = "overdue"
	InstUpcoming = "upcoming"
)

// InstallmentStatus is an installment with its paid amount and state.
type InstallmentStatus struct {
	domain.Installment
	Paid   int64  `json:"paid"`
	Status string `json:"status"`
}

// AllocateInstallments spreads the paid amount over installments in due
// order (oldest first) and derives each state at the given time.
func AllocateInstallments(inst []domain.Installment, paid int64, now time.Time) []InstallmentStatus {
	sort.Slice(inst, func(i, j int) bool { return inst[i].DueDate.Before(inst[j].DueDate) })
	out := make([]InstallmentStatus, 0, len(inst))
	left := paid
	for _, in := range inst {
		take := in.Amount
		if left < take {
			take = left
		}
		if take < 0 {
			take = 0
		}
		left -= take
		st := InstallmentStatus{Installment: in, Paid: take}
		switch {
		case take >= in.Amount:
			st.Status = InstPaid
		case in.DueDate.Before(now):
			st.Status = InstOverdue
		case take > 0:
			st.Status = InstPartial
		default:
			st.Status = InstUpcoming
		}
		out = append(out, st)
	}
	return out
}

// FeeSummary describes one fee with its payments and installments.
type FeeSummary struct {
	Fee          domain.Fee          `json:"fee"`
	Net          int64               `json:"net"`
	Paid         int64               `json:"paid"`
	Remaining    int64               `json:"remaining"`
	Installments []InstallmentStatus `json:"installments"`
}

// StudentSummary is the financial overview of a student (visible to the
// student, their guardians and finance staff).
type StudentSummary struct {
	StudentID string                 `json:"studentId"`
	Fees      []FeeSummary           `json:"fees"`
	Net       int64                  `json:"net"`
	Paid      int64                  `json:"paid"`
	Remaining int64                  `json:"remaining"`
	Payments  []domain.PaymentRecord `json:"payments"`
}

// SummaryFor builds a student's fee, installment and payment overview.
func (s *Service) SummaryFor(ctx context.Context, studentID string) (*StudentSummary, error) {
	fees, err := s.FeesOf(ctx, studentID)
	if err != nil {
		return nil, err
	}
	payments, err := s.payments.Find(ctx, bson.M{"studentId": studentID}, mongox.FindOpts{Sort: bson.D{{Key: "paidAt", Value: -1}}, Limit: 500})
	if err != nil {
		return nil, err
	}
	sum := &StudentSummary{StudentID: studentID, Fees: []FeeSummary{}, Payments: payments}
	now := timex.Now()
	for _, f := range fees {
		fs, err := s.feeSummary(ctx, f, payments, now)
		if err != nil {
			return nil, err
		}
		sum.Fees = append(sum.Fees, fs)
		sum.Net += fs.Net
		sum.Paid += fs.Paid
	}
	sum.Remaining = sum.Net - sum.Paid
	return sum, nil
}

// feeSummary computes the paid/remaining amounts and installment states of one fee.
func (s *Service) feeSummary(ctx context.Context, f domain.Fee, payments []domain.PaymentRecord, now time.Time) (FeeSummary, error) {
	var paid int64
	for _, p := range payments {
		if p.FeeID == f.ID {
			paid += p.Amount
		}
	}
	inst, err := s.insts.Find(ctx, bson.M{"feeId": f.ID}, mongox.FindOpts{})
	if err != nil {
		return FeeSummary{}, err
	}
	net := f.Total - f.Discount
	return FeeSummary{Fee: f, Net: net, Paid: paid, Remaining: net - paid, Installments: AllocateInstallments(inst, paid, now)}, nil
}

// OverdueItem is an unpaid, past-due installment.
type OverdueItem struct {
	StudentID   string    `json:"studentId"`
	StudentName string    `json:"studentName"`
	FeeID       string    `json:"feeId"`
	Installment int       `json:"installment"`
	DueDate     time.Time `json:"dueDate"`
	Amount      int64     `json:"amount"`
	Unpaid      int64     `json:"unpaid"`
}

// Overdue lists all unpaid installments due before now (plus those due within
// upcomingDays when upcomingDays > 0), oldest first.
func (s *Service) Overdue(ctx context.Context, upcomingDays int) ([]OverdueItem, error) {
	fees, err := s.fees.Find(ctx, bson.M{}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	now := timex.Now()
	horizon := now.AddDate(0, 0, upcomingDays)
	var out []OverdueItem
	ids := []string{}
	for _, f := range fees {
		paid, err := s.paidOnFee(ctx, f.ID)
		if err != nil {
			return nil, err
		}
		inst, err := s.insts.Find(ctx, bson.M{"feeId": f.ID}, mongox.FindOpts{})
		if err != nil {
			return nil, err
		}
		for _, st := range AllocateInstallments(inst, paid, now) {
			if st.Status == InstPaid || st.DueDate.After(horizon) {
				continue
			}
			out = append(out, OverdueItem{StudentID: f.StudentID, FeeID: f.ID, Installment: st.Seq, DueDate: st.DueDate, Amount: st.Amount, Unpaid: st.Amount - st.Paid})
			ids = append(ids, f.StudentID)
		}
	}
	names, _ := s.dir.DisplayNames(ctx, ids)
	for i := range out {
		out[i].StudentName = names[out[i].StudentID]
	}
	sort.Slice(out, func(i, j int) bool { return out[i].DueDate.Before(out[j].DueDate) })
	return out, nil
}

// InstallmentsDue returns unpaid installments of the given students whose due
// date falls in [from, to) (used by the calendar).
func (s *Service) InstallmentsDue(ctx context.Context, studentIDs []string, from, to time.Time) ([]OverdueItem, error) {
	var out []OverdueItem
	now := timex.Now()
	for _, sid := range studentIDs {
		fees, err := s.fees.Find(ctx, bson.M{"studentId": sid}, mongox.FindOpts{})
		if err != nil {
			return nil, err
		}
		for _, f := range fees {
			paid, err := s.paidOnFee(ctx, f.ID)
			if err != nil {
				return nil, err
			}
			inst, err := s.insts.Find(ctx, bson.M{"feeId": f.ID, "dueDate": bson.M{"$gte": from, "$lt": to}}, mongox.FindOpts{})
			if err != nil {
				return nil, err
			}
			all, err := s.insts.Find(ctx, bson.M{"feeId": f.ID}, mongox.FindOpts{})
			if err != nil {
				return nil, err
			}
			status := map[string]InstallmentStatus{}
			for _, st := range AllocateInstallments(all, paid, now) {
				status[st.ID] = st
			}
			for _, in := range inst {
				if st := status[in.ID]; st.Status != InstPaid {
					out = append(out, OverdueItem{StudentID: sid, FeeID: f.ID, Installment: in.Seq, DueDate: in.DueDate, Amount: in.Amount, Unpaid: in.Amount - st.Paid})
				}
			}
		}
	}
	return out, nil
}
