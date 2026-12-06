package sms

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
)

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
	if err := s.batches.Insert(ctx, b); err != nil {
		return nil, err
	}
	for _, p := range phones {
		row, err := s.build(ctx, Request{To: p, Body: in.Body, Category: in.Category}, status)
		if err != nil {
			return nil, err
		}
		row.BatchID = b.ID
		if err := s.outbox.Insert(ctx, row); err != nil {
			return nil, err
		}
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

// DecideBatch approves (queues) or rejects (cancels) a pending batch.
func (s *Service) DecideBatch(ctx context.Context, id, by string, approve bool) (*domain.SMSBatch, error) {
	b, err := s.batches.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	if b.Status != domain.BatchPending {
		return nil, apperr.Conflict("the batch has already been decided")
	}
	newBatch, newRow := domain.BatchRejected, domain.SMSCancelled
	if approve {
		newBatch, newRow = domain.BatchApproved, domain.SMSQueued
	}
	if _, err := s.outbox.Raw(ctx, bson.M{"batchId": id, "status": domain.SMSHeld}, bson.M{"$set": bson.M{"status": newRow}}, true); err != nil {
		return nil, err
	}
	if err := s.batches.Update(ctx, id, bson.M{"status": newBatch, "decidedBy": by}); err != nil {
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
