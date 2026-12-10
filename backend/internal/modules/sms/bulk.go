package sms

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
)

// insertChunk is the number of outbox rows written per InsertMany call.
const insertChunk = 1000

// BulkInput describes a bulk send to users and/or whole courses.
type BulkInput struct {
	Title            string   `json:"title"`
	Category         string   `json:"category"`
	Body             string   `json:"body"`
	UserIDs          []string `json:"userIds"`
	CourseIDs        []string `json:"courseIds"`
	IncludeGuardians bool     `json:"includeGuardians"`
	DryRun           bool     `json:"dryRun"`
}

// BatchResult is the outcome of creating (or previewing) a bulk send.
type BatchResult struct {
	Batch            *domain.SMSBatch `json:"batch,omitempty"`
	Recipients       int              `json:"recipients"`
	DryRun           bool             `json:"dryRun"`
	RequiresApproval bool             `json:"requiresApproval"`
}

// audienceUserIDs collects the user IDs of the explicit users and course members.
func (s *Service) audienceUserIDs(ctx context.Context, in BulkInput) ([]string, error) {
	ids := append([]string(nil), in.UserIDs...)
	if len(in.CourseIDs) > 0 && s.courses == nil {
		return nil, apperr.Internal(nil)
	}
	for _, c := range in.CourseIDs {
		m, err := s.courses.MemberIDs(ctx, c)
		if err != nil {
			return nil, err
		}
		ids = append(ids, m...)
	}
	return ids, nil
}

// CreateBatch resolves the audience and queues (or holds for approval) one
// message per distinct phone number. With DryRun only the count is returned.
func (s *Service) CreateBatch(ctx context.Context, by string, in BulkInput) (*BatchResult, error) {
	if strings.TrimSpace(in.Body) == "" {
		return nil, apperr.Validation("body is required")
	}
	if in.Category != domain.SMSService && in.Category != domain.SMSPromo {
		return nil, apperr.Validation("category must be service or promo")
	}
	ids, err := s.audienceUserIDs(ctx, in)
	if err != nil {
		return nil, err
	}
	phones, err := s.dir.PhonesFor(ctx, ids, in.IncludeGuardians)
	if err != nil {
		return nil, err
	}
	if in.Category == domain.SMSPromo {
		phones = s.dropOptedOut(ctx, phones)
	}
	app, err := s.settings.App(ctx)
	if err != nil {
		return nil, err
	}
	res := &BatchResult{Recipients: len(phones), DryRun: in.DryRun, RequiresApproval: app.BulkSMSApproval}
	if in.DryRun || len(phones) == 0 {
		return res, nil
	}
	status, batchStatus := domain.SMSQueued, domain.BatchApproved
	if app.BulkSMSApproval {
		status, batchStatus = domain.SMSHeld, domain.BatchPending
	}
	b := &domain.SMSBatch{Title: in.Title, Category: in.Category, Body: in.Body, RecipientCount: len(phones), Status: batchStatus}
	b.CreatedBy = by
	// The batch and all of its messages are written in one transaction: a
	// failure half way must not leave a batch with only some of its recipients
	// (or, worse, queued messages that belong to no batch).
	err = s.client.WithTx(ctx, func(ctx context.Context) error {
		if err := s.batches.Insert(ctx, b); err != nil {
			return err
		}
		for start := 0; start < len(phones); start += insertChunk {
			end := start + insertChunk
			if end > len(phones) {
				end = len(phones)
			}
			rows := make([]*domain.SMSOutbox, 0, end-start)
			for _, p := range phones[start:end] {
				row, err := s.build(ctx, Request{To: p, Body: in.Body, Category: in.Category}, status)
				if err != nil {
					return err
				}
				row.BatchID = b.ID
				rows = append(rows, row)
			}
			if err := s.outbox.InsertMany(ctx, rows); err != nil {
				return err
			}
		}
		return nil
	})
	if err != nil {
		return nil, err
	}
	res.Batch = b
	return res, nil
}

// dropOptedOut removes phone numbers that declined promotional SMS.
func (s *Service) dropOptedOut(ctx context.Context, phones []string) []string {
	out := make([]string, 0, len(phones))
	for _, p := range phones {
		if opted, err := s.optouts.Exists(ctx, bson.M{"phone": p}); err == nil && !opted {
			out = append(out, p)
		}
	}
	return out
}

// DecideBatch approves (queues) or rejects (cancels) a pending batch. The
// batch status flips first and conditionally, so concurrent decisions cannot
// both succeed, and the messages follow in the same transaction.
func (s *Service) DecideBatch(ctx context.Context, id, by string, approve bool) (*domain.SMSBatch, error) {
	newBatch, newRow := domain.BatchRejected, domain.SMSCancelled
	if approve {
		newBatch, newRow = domain.BatchApproved, domain.SMSQueued
	}
	err := s.client.WithTx(ctx, func(ctx context.Context) error {
		n, err := s.batches.Raw(ctx, bson.M{"_id": id, "status": domain.BatchPending},
			bson.M{"$set": bson.M{"status": newBatch, "decidedBy": by}}, false)
		if err != nil {
			return err
		}
		if n == 0 {
			if _, err := s.batches.Get(ctx, id); err != nil {
				return err
			}
			return apperr.Conflict("the batch has already been decided")
		}
		_, err = s.outbox.Raw(ctx, bson.M{"batchId": id, "status": domain.SMSHeld}, bson.M{"$set": bson.M{"status": newRow}}, true)
		return err
	})
	if err != nil {
		return nil, err
	}
	return s.batches.Get(ctx, id)
}

// ListBatches returns bulk batches, newest first.
func (s *Service) ListBatches(ctx context.Context, status string) ([]domain.SMSBatch, error) {
	q := bson.M{}
	if status != "" {
		q["status"] = status
	}
	return s.batches.Find(ctx, q, findNewest())
}
