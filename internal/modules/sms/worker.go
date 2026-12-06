package sms

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo/options"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
)

// maxAttempts is the number of delivery attempts before a message fails.
const maxAttempts = 5

// backoff is the wait before retry number n (1-based).
var backoff = []time.Duration{time.Minute, 5 * time.Minute, 15 * time.Minute, 30 * time.Minute, time.Hour}

// stuckAfter is how long a message may stay in "sending" before it is assumed
// to have been orphaned by a crash between the claim and the provider call.
const stuckAfter = 5 * time.Minute

// recoverEvery is how often the worker looks for orphaned messages.
const recoverEvery = time.Minute

// Run delivers queued messages until ctx is cancelled (~10 messages/second).
// Messages orphaned in "sending" (the process died after claiming them) are
// put back in the queue, or failed when they are out of attempts.
func (s *Service) Run(ctx context.Context) {
	t := time.NewTicker(5 * time.Second)
	defer t.Stop()
	var lastRecover time.Time
	for {
		if time.Since(lastRecover) >= recoverEvery {
			s.recoverStuck(ctx)
			lastRecover = time.Now()
		}
		for s.deliverOne(ctx) {
			select {
			case <-ctx.Done():
				return
			case <-time.After(100 * time.Millisecond):
			}
		}
		select {
		case <-ctx.Done():
			return
		case <-t.C:
		}
	}
}

// recoverStuck repairs rows that are still "sending" long after they were
// claimed. A row with attempts left goes back to the queue (delivery is
// at-least-once: if the provider had accepted the message just before the
// crash, the recipient may receive it twice); a row without attempts left is
// marked failed so it shows up in the admin outbox instead of vanishing.
func (s *Service) recoverStuck(ctx context.Context) {
	now := timex.Now()
	stale := bson.M{"status": domain.SMSSending, "updatedAt": bson.M{"$lt": now.Add(-stuckAfter)}}
	exhausted := bson.M{"status": domain.SMSSending, "updatedAt": bson.M{"$lt": now.Add(-stuckAfter)}, "attempts": bson.M{"$gte": maxAttempts}}
	res, err := s.outbox.Col().UpdateMany(ctx, exhausted, bson.M{
		"$set": bson.M{"status": domain.SMSFailed, "error": "delivery interrupted: the process stopped while sending", "updatedAt": now},
		"$inc": bson.M{"version": 1}})
	if err != nil {
		s.log.Error("sms: failing exhausted stuck rows failed", "err", err)
	} else if res.ModifiedCount > 0 {
		s.log.Warn("sms: stuck messages marked failed", "count", res.ModifiedCount)
	}
	stale["attempts"] = bson.M{"$lt": maxAttempts}
	res, err = s.outbox.Col().UpdateMany(ctx, stale, bson.M{
		"$set": bson.M{"status": domain.SMSQueued, "nextAttemptAt": now, "error": "re-queued after an interrupted delivery", "updatedAt": now},
		"$inc": bson.M{"version": 1}})
	if err != nil {
		s.log.Error("sms: re-queueing stuck rows failed", "err", err)
	} else if res.ModifiedCount > 0 {
		s.log.Warn("sms: stuck messages re-queued", "count", res.ModifiedCount)
	}
}

// deliverOne claims and sends one due message; it reports whether one was processed.
func (s *Service) deliverOne(ctx context.Context) bool {
	now := timex.Now()
	var row domain.SMSOutbox
	err := s.outbox.Col().FindOneAndUpdate(ctx,
		bson.M{"status": domain.SMSQueued, "nextAttemptAt": bson.M{"$lte": now}},
		bson.M{"$set": bson.M{"status": domain.SMSSending, "updatedAt": now}, "$inc": bson.M{"attempts": 1}},
		options.FindOneAndUpdate().SetSort(bson.D{{Key: "nextAttemptAt", Value: 1}}).SetReturnDocument(options.After),
	).Decode(&row)
	if err != nil {
		return false
	}
	id, sendErr := s.send(ctx, row)
	set := bson.M{"updatedAt": timex.Now()}
	switch {
	case sendErr == nil:
		set["status"], set["providerMessageId"], set["sentAt"] = domain.SMSSent, id, timex.Now()
	case row.Attempts >= maxAttempts:
		set["status"], set["error"] = domain.SMSFailed, sendErr.Error()
		s.log.Error("sms: delivery failed permanently", "to", row.To, "err", sendErr)
	default:
		set["status"], set["error"] = domain.SMSQueued, sendErr.Error()
		set["nextAttemptAt"] = timex.Now().Add(backoff[row.Attempts-1])
	}
	if _, err := s.outbox.Col().UpdateOne(ctx, bson.M{"_id": row.ID}, bson.M{"$set": set}); err != nil {
		s.log.Error("sms: outbox update failed", "err", err)
	}
	return true
}

// send hands a row to the provider (pattern when the template maps to one).
func (s *Service) send(ctx context.Context, row domain.SMSOutbox) (string, error) {
	if row.TemplateKey != "" {
		if t, err := s.templates.FindOneOrNil(ctx, bson.M{"key": row.TemplateKey}); err == nil && t != nil && t.ProviderTemplateID != "" {
			return s.provider.SendPattern(ctx, row.To, t.ProviderTemplateID, row.Params)
		}
	}
	return s.provider.SendText(ctx, row.To, row.Body)
}
