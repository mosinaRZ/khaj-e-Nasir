package finance

import (
	"context"
	"fmt"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// nowUTC returns the current UTC time.
func nowUTC() time.Time { return timex.Now() }

// Payment methods.
var paymentMethods = map[string]bool{"cash": true, "card_to_card": true, "pos": true, "other": true}

// PaymentInput records a received payment (rials).
type PaymentInput struct {
	StudentID     string    `json:"studentId"`
	FeeID         string    `json:"feeId"`
	InstallmentID string    `json:"installmentId"`
	Amount        int64     `json:"amount"`
	PaidAt        time.Time `json:"paidAt"`
	Method        string    `json:"method"`
	Reference     string    `json:"reference"`
	Note          string    `json:"note"`
}

// RecordPayment stores a payment with a receipt number and its ledger line
// atomically. Every payment belongs to a fee (and, optionally, to one of its
// installments); overpaying the fee is rejected.
//
// The overpayment check runs inside the same transaction as the insert and the
// transaction first writes the fee document. Two concurrent payments for one
// fee therefore collide on that write: the driver retries the loser, which then
// sees the winner's payment, so the sum can never exceed the fee.
func (s *Service) RecordPayment(ctx context.Context, in PaymentInput, by string) (*domain.PaymentRecord, error) {
	in.FeeID, in.InstallmentID = strings.TrimSpace(in.FeeID), strings.TrimSpace(in.InstallmentID)
	if in.Amount <= 0 || !paymentMethods[in.Method] {
		return nil, apperr.Validation("amount must be positive and method one of cash, card_to_card, pos, other")
	}
	if in.FeeID == "" {
		return nil, apperr.Validation("feeId is required: a payment is always recorded against a fee")
	}
	st, err := s.dir.Get(ctx, in.StudentID)
	if err != nil {
		return nil, err
	}
	if st.Kind != domain.KindStudent {
		return nil, apperr.Validation("payments are recorded for students")
	}
	paidAt := in.PaidAt.UTC()
	if in.PaidAt.IsZero() {
		paidAt = timex.Now()
	}
	p := &domain.PaymentRecord{StudentID: in.StudentID, FeeID: in.FeeID, InstallmentID: in.InstallmentID, Amount: in.Amount,
		PaidAt: paidAt, Method: in.Method, Reference: strings.TrimSpace(in.Reference), Note: in.Note}
	p.CreatedBy = by
	err = s.client.WithTx(ctx, func(ctx context.Context) error {
		if err := s.fees.Update(ctx, in.FeeID, bson.M{}); err != nil {
			return err
		}
		if err := s.checkOverpay(ctx, in); err != nil {
			return err
		}
		n, err := mongox.NextSeq(ctx, s.client.DB, "receipt")
		if err != nil {
			return err
		}
		p.ReceiptNo = fmt.Sprintf("R-%06d", n)
		if err := s.payments.Insert(ctx, p); err != nil {
			return err
		}
		return s.addLedger(ctx, domain.LedgerPayment, domain.DirIn, p.Amount, "payment", p.ID, p.StudentID, "", p.PaidAt, p.ReceiptNo)
	})
	if err != nil {
		return nil, err
	}
	return p, nil
}

// checkOverpay verifies that the fee belongs to the student, that the
// installment (when given) belongs to the fee, and that the payment does not
// exceed what is still owed. It must run inside the payment's transaction.
func (s *Service) checkOverpay(ctx context.Context, in PaymentInput) error {
	f, err := s.fees.Get(ctx, in.FeeID)
	if err != nil {
		return err
	}
	if f.StudentID != in.StudentID {
		return apperr.Validation("the fee belongs to another student")
	}
	if in.InstallmentID != "" {
		inst, err := s.insts.Get(ctx, in.InstallmentID)
		if err != nil {
			return err
		}
		if inst.FeeID != in.FeeID {
			return apperr.Validation("the installment belongs to another fee")
		}
	}
	paid, err := s.paidOnFee(ctx, in.FeeID)
	if err != nil {
		return err
	}
	if paid+in.Amount > f.Total-f.Discount {
		return apperr.Conflict("the payment exceeds the remaining fee").WithCode("overpayment")
	}
	return nil
}

// paidOnFee sums the (signed) payments recorded against a fee.
func (s *Service) paidOnFee(ctx context.Context, feeID string) (int64, error) {
	list, err := s.payments.Find(ctx, bson.M{"feeId": feeID}, mongox.FindOpts{})
	if err != nil {
		return 0, err
	}
	var sum int64
	for _, p := range list {
		sum += p.Amount
	}
	return sum, nil
}

// ReversePayment appends a negative payment that cancels an earlier one.
func (s *Service) ReversePayment(ctx context.Context, id, reason, by string) (*domain.PaymentRecord, error) {
	orig, err := s.payments.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if orig.ReversalOf != "" || orig.Amount <= 0 {
		return nil, apperr.Conflict("a reversal cannot be reversed")
	}
	rev := &domain.PaymentRecord{StudentID: orig.StudentID, FeeID: orig.FeeID, InstallmentID: orig.InstallmentID, Amount: -orig.Amount,
		PaidAt: timex.Now(), Method: orig.Method, Reference: orig.Reference, Note: "reversal: " + strings.TrimSpace(reason), ReversalOf: orig.ID}
	rev.CreatedBy = by
	err = s.client.WithTx(ctx, func(ctx context.Context) error {
		n, err := mongox.NextSeq(ctx, s.client.DB, "receipt")
		if err != nil {
			return err
		}
		rev.ReceiptNo = fmt.Sprintf("R-%06d", n)
		if err := s.payments.Insert(ctx, rev); err != nil {
			return err
		}
		return s.addLedger(ctx, domain.LedgerPayment, domain.DirIn, rev.Amount, "payment", rev.ID, rev.StudentID, "", rev.PaidAt, "reversal of "+orig.ReceiptNo)
	})
	if err != nil {
		if apperr.Is(err, "duplicate") {
			return nil, apperr.Conflict("the payment was already reversed")
		}
		return nil, err
	}
	return rev, nil
}

// GetPayment returns one payment.
func (s *Service) GetPayment(ctx context.Context, id string) (*domain.PaymentRecord, error) {
	return s.payments.Get(ctx, id)
}

// ListPayments returns payments, newest first, optionally for one student / range.
func (s *Service) ListPayments(ctx context.Context, studentID string, from, to time.Time, page, limit int) (*mongox.Page[domain.PaymentRecord], error) {
	q := bson.M{}
	if studentID != "" {
		q["studentId"] = studentID
	}
	if !from.IsZero() || !to.IsZero() {
		r := bson.M{}
		if !from.IsZero() {
			r["$gte"] = from
		}
		if !to.IsZero() {
			r["$lt"] = to
		}
		q["paidAt"] = r
	}
	return s.payments.FindPage(ctx, q, bson.D{{Key: "paidAt", Value: -1}}, page, limit)
}
