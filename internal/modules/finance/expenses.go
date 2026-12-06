package finance

import (
	"context"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// ExpenseInput records an institute expense (rials).
type ExpenseInput struct {
	Category string    `json:"category"`
	Title    string    `json:"title"`
	Amount   int64     `json:"amount"`
	SpentAt  time.Time `json:"spentAt"`
	Note     string    `json:"note"`
}

// RecordExpense stores an expense and its ledger line atomically.
func (s *Service) RecordExpense(ctx context.Context, in ExpenseInput, by string) (*domain.Expense, error) {
	if in.Amount <= 0 || strings.TrimSpace(in.Title) == "" || strings.TrimSpace(in.Category) == "" {
		return nil, apperr.Validation("category, title and a positive amount are required")
	}
	at := in.SpentAt.UTC()
	if in.SpentAt.IsZero() {
		at = timex.Now()
	}
	e := &domain.Expense{Category: strings.TrimSpace(in.Category), Title: strings.TrimSpace(in.Title), Amount: in.Amount, SpentAt: at, Note: in.Note}
	e.CreatedBy = by
	err := s.client.WithTx(ctx, func(ctx context.Context) error {
		if err := s.expenses.Insert(ctx, e); err != nil {
			return err
		}
		return s.addLedger(ctx, domain.LedgerExpense, domain.DirOut, e.Amount, "expense", e.ID, "", "", at, e.Title)
	})
	if err != nil {
		return nil, err
	}
	return e, nil
}

// ReverseExpense appends a negative expense that cancels an earlier one.
func (s *Service) ReverseExpense(ctx context.Context, id, reason, by string) (*domain.Expense, error) {
	orig, err := s.expenses.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if orig.ReversalOf != "" || orig.Amount <= 0 {
		return nil, apperr.Conflict("a reversal cannot be reversed")
	}
	rev := &domain.Expense{Category: orig.Category, Title: "reversal: " + orig.Title, Amount: -orig.Amount, SpentAt: timex.Now(),
		Note: strings.TrimSpace(reason), ReversalOf: orig.ID}
	rev.CreatedBy = by
	err = s.client.WithTx(ctx, func(ctx context.Context) error {
		if err := s.expenses.Insert(ctx, rev); err != nil {
			return err
		}
		return s.addLedger(ctx, domain.LedgerExpense, domain.DirOut, rev.Amount, "expense", rev.ID, "", "", rev.SpentAt, "reversal of "+orig.Title)
	})
	if err != nil {
		if apperr.Is(err, "duplicate") {
			return nil, apperr.Conflict("the expense was already reversed")
		}
		return nil, err
	}
	return rev, nil
}

// ListExpenses returns expenses, newest first, optionally limited to a range/category.
func (s *Service) ListExpenses(ctx context.Context, category string, from, to time.Time, page, limit int) (*mongox.Page[domain.Expense], error) {
	q := bson.M{}
	if category != "" {
		q["category"] = category
	}
	if !from.IsZero() || !to.IsZero() {
		r := bson.M{}
		if !from.IsZero() {
			r["$gte"] = from
		}
		if !to.IsZero() {
			r["$lt"] = to
		}
		q["spentAt"] = r
	}
	return s.expenses.FindPage(ctx, q, bson.D{{Key: "spentAt", Value: -1}}, page, limit)
}
