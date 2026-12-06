package finance

import (
	"context"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// InstallmentInput is one scheduled part of a fee.
type InstallmentInput struct {
	DueDate time.Time `json:"dueDate"`
	Amount  int64     `json:"amount"`
}

// FeeInput defines the tuition of a student in a course (amounts in rials).
type FeeInput struct {
	CourseID     string             `json:"courseId"`
	StudentID    string             `json:"studentId"`
	Total        int64              `json:"total"`
	Discount     int64              `json:"discount"`
	Note         string             `json:"note"`
	Installments []InstallmentInput `json:"installments"`
}

// validateFee checks totals and that installments add up to the net fee.
func validateFee(in FeeInput) error {
	if in.Total <= 0 || in.Discount < 0 || in.Discount > in.Total {
		return apperr.Validation("total must be positive and discount between 0 and total")
	}
	if len(in.Installments) == 0 {
		return nil
	}
	var sum int64
	for _, i := range in.Installments {
		if i.Amount <= 0 {
			return apperr.Validation("every installment amount must be positive")
		}
		sum += i.Amount
	}
	if sum != in.Total-in.Discount {
		return apperr.Validation("installments must add up to total minus discount")
	}
	return nil
}

// CreateFee stores a fee with its installments (one fee per student and course).
func (s *Service) CreateFee(ctx context.Context, in FeeInput, by string) (*domain.Fee, error) {
	if err := validateFee(in); err != nil {
		return nil, err
	}
	st, err := s.dir.Get(ctx, in.StudentID)
	if err != nil {
		return nil, err
	}
	if st.Kind != domain.KindStudent || strings.TrimSpace(in.CourseID) == "" {
		return nil, apperr.Validation("studentId must be a student and courseId is required")
	}
	f := &domain.Fee{CourseID: in.CourseID, StudentID: in.StudentID, Total: in.Total, Discount: in.Discount, Note: in.Note}
	f.CreatedBy = by
	err = s.client.WithTx(ctx, func(ctx context.Context) error {
		if err := s.fees.Insert(ctx, f); err != nil {
			return err
		}
		if err := s.insertInstallments(ctx, f, in.Installments, by); err != nil {
			return err
		}
		return s.addLedger(ctx, domain.LedgerFee, domain.DirIn, f.Total-f.Discount, "fee", f.ID, f.StudentID, "", time.Time{}, "tuition defined")
	})
	if err != nil {
		return nil, err
	}
	return f, nil
}

// insertInstallments stores installments for a fee (or one lump-sum installment).
func (s *Service) insertInstallments(ctx context.Context, f *domain.Fee, in []InstallmentInput, by string) error {
	if len(in) == 0 {
		return nil
	}
	for i, x := range in {
		row := &domain.Installment{FeeID: f.ID, StudentID: f.StudentID, Seq: i + 1, DueDate: x.DueDate.UTC(), Amount: x.Amount}
		row.CreatedBy = by
		if err := s.insts.Insert(ctx, row); err != nil {
			return err
		}
	}
	return nil
}

// ReplaceFee changes a fee that has no payments yet (otherwise use reversals).
func (s *Service) ReplaceFee(ctx context.Context, id string, in FeeInput, by string) (*domain.Fee, error) {
	if err := validateFee(in); err != nil {
		return nil, err
	}
	f, err := s.fees.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	paid, err := s.payments.Exists(ctx, bson.M{"feeId": id})
	if err != nil {
		return nil, err
	}
	if paid {
		return nil, apperr.Conflict("the fee already has payments and cannot be replaced").WithCode("fee_has_payments")
	}
	err = s.client.WithTx(ctx, func(ctx context.Context) error {
		if _, err := s.insts.Raw(ctx, bson.M{"feeId": id}, bson.M{"$set": bson.M{"deletedAt": nowUTC()}}, true); err != nil {
			return err
		}
		if err := s.fees.Update(ctx, id, bson.M{"total": in.Total, "discount": in.Discount, "note": in.Note}); err != nil {
			return err
		}
		if err := s.insertInstallments(ctx, f, in.Installments, by); err != nil {
			return err
		}
		return s.addLedger(ctx, domain.LedgerFee, domain.DirIn, (in.Total-in.Discount)-(f.Total-f.Discount), "fee", id, f.StudentID, "", time.Time{}, "tuition changed")
	})
	if err != nil {
		return nil, err
	}
	return s.fees.Get(ctx, id)
}

// FeesOf returns a student's fees.
func (s *Service) FeesOf(ctx context.Context, studentID string) ([]domain.Fee, error) {
	return s.fees.Find(ctx, bson.M{"studentId": studentID}, mongox.FindOpts{})
}
