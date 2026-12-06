// Package jobs is a persistent timer service backed by MongoDB (no Redis).
// Modules register handlers by kind and schedule idempotent jobs by key
// (exam reminders, recording purges, ...).
package jobs

import (
	"context"
	"log/slog"
	"strings"
	"sync"
	"time"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo/options"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/idgen"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/mongox"
)

// HandlerFunc executes one due job.
type HandlerFunc func(ctx context.Context, job domain.ScheduledJob) error

// maxAttempts is how often a failing job is retried before it is marked failed.
const maxAttempts = 5

// Scheduler persists jobs and runs due ones in a background loop.
type Scheduler struct {
	store    *mongox.Store[domain.ScheduledJob]
	mu       sync.RWMutex
	handlers map[string]HandlerFunc
	log      *slog.Logger
}

// NewScheduler creates the scheduler.
func NewScheduler(c *mongox.Client, log *slog.Logger) *Scheduler {
	return &Scheduler{store: mongox.NewStore[domain.ScheduledJob](c.DB, domain.ColJobs), handlers: map[string]HandlerFunc{}, log: log}
}

// EnsureIndexes creates the collection indexes.
func (s *Scheduler) EnsureIndexes(ctx context.Context) error {
	return mongox.EnsureIndexes(ctx, s.store.Col(), mongox.Unique("key"), mongox.Idx("status", "runAt"))
}

// Register binds a handler to a job kind.
func (s *Scheduler) Register(kind string, h HandlerFunc) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.handlers[kind] = h
}

// Schedule creates or resets the job identified by key to run at runAt.
// Calling it again with the same key reschedules instead of duplicating.
func (s *Scheduler) Schedule(ctx context.Context, kind, key string, runAt time.Time, payload map[string]any) error {
	now := timex.Now()
	_, err := s.store.Col().UpdateOne(ctx, bson.M{"key": key}, bson.M{
		"$set": bson.M{"kind": kind, "runAt": runAt.UTC(), "payload": payload, "status": "pending",
			"attempts": 0, "updatedAt": now},
		"$unset":       bson.M{"lockedAt": "", "lastError": "", "deletedAt": ""},
		"$setOnInsert": bson.M{"_id": idgen.New(), "createdAt": now},
		"$inc":         bson.M{"version": 1},
	}, options.Update().SetUpsert(true))
	return err
}

// CancelPrefix cancels every pending job whose key starts with prefix.
func (s *Scheduler) CancelPrefix(ctx context.Context, prefix string) (int64, error) {
	res, err := s.store.Col().UpdateMany(ctx,
		bson.M{"status": "pending", "key": bson.M{"$regex": "^" + regexQuote(prefix)}},
		bson.M{"$set": bson.M{"status": "cancelled", "updatedAt": timex.Now()}})
	if err != nil {
		return 0, err
	}
	return res.ModifiedCount, nil
}

// regexQuote escapes regex metacharacters in a literal key prefix.
func regexQuote(s string) string {
	var b strings.Builder
	for _, r := range s {
		if strings.ContainsRune(`\.+*?()|[]{}^$`, r) {
			b.WriteRune('\\')
		}
		b.WriteRune(r)
	}
	return b.String()
}

// Run polls for due jobs until ctx is cancelled.
func (s *Scheduler) Run(ctx context.Context) {
	t := time.NewTicker(10 * time.Second)
	defer t.Stop()
	for {
		s.recoverStuck(ctx)
		for s.runOne(ctx) {
		}
		select {
		case <-ctx.Done():
			return
		case <-t.C:
		}
	}
}

// recoverStuck returns jobs that were running for too long back to pending.
func (s *Scheduler) recoverStuck(ctx context.Context) {
	_, err := s.store.Col().UpdateMany(ctx,
		bson.M{"status": "running", "lockedAt": bson.M{"$lt": timex.Now().Add(-5 * time.Minute)}},
		bson.M{"$set": bson.M{"status": "pending"}})
	if err != nil {
		s.log.Error("jobs: recover stuck failed", "err", err)
	}
}

// runOne claims and executes one due job; it reports whether a job was run.
func (s *Scheduler) runOne(ctx context.Context) bool {
	now := timex.Now()
	var job domain.ScheduledJob
	err := s.store.Col().FindOneAndUpdate(ctx,
		bson.M{"status": "pending", "runAt": bson.M{"$lte": now}},
		bson.M{"$set": bson.M{"status": "running", "lockedAt": now}, "$inc": bson.M{"attempts": 1}},
		options.FindOneAndUpdate().SetSort(bson.D{{Key: "runAt", Value: 1}}).SetReturnDocument(options.After),
	).Decode(&job)
	if err != nil {
		return false
	}
	s.mu.RLock()
	h := s.handlers[job.Kind]
	s.mu.RUnlock()
	var runErr error
	if h == nil {
		runErr = errUnknownKind
	} else {
		runErr = h(ctx, job)
	}
	s.finish(ctx, job, runErr)
	return true
}

// finish records the outcome of a job run, scheduling retries with backoff.
func (s *Scheduler) finish(ctx context.Context, job domain.ScheduledJob, runErr error) {
	set := bson.M{"updatedAt": timex.Now()}
	switch {
	case runErr == nil:
		set["status"] = "done"
	case job.Attempts >= maxAttempts:
		set["status"], set["lastError"] = "failed", runErr.Error()
		s.log.Error("jobs: job failed permanently", "kind", job.Kind, "key", job.Key, "err", runErr)
	default:
		set["status"], set["lastError"] = "pending", runErr.Error()
		set["runAt"] = timex.Now().Add(time.Duration(job.Attempts) * time.Minute)
	}
	if _, err := s.store.Col().UpdateOne(ctx, bson.M{"_id": job.ID}, bson.M{"$set": set}); err != nil {
		s.log.Error("jobs: finish update failed", "err", err)
	}
}
