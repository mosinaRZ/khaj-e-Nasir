package datasync

import (
	"context"
	"encoding/json"
	"sort"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/logx"
	"khajenasir-man/internal/platform/mongox"
)

// PushHandler applies one queued client write (registered per op type).
type PushHandler func(ctx context.Context, p authctx.Principal, payload json.RawMessage) error

// PushOp is one queued client write.
type PushOp struct {
	OpID    string          `json:"opId"`
	Type    string          `json:"type"`
	Payload json.RawMessage `json:"payload"`
}

// PushResult is the outcome of one pushed op.
type PushResult struct {
	OpID   string `json:"opId"`
	Status string `json:"status"` // ok | error
	Code   string `json:"code,omitempty"`
	Error  string `json:"error,omitempty"`
}

// opRecord stores the result of an applied op so retries are idempotent.
type opRecord struct {
	mongox.Base `bson:",inline"`
	UserID      string `bson:"userId"`
	OpID        string `bson:"opId"`
	Status      string `bson:"status"`
	Code        string `bson:"code,omitempty"`
	Error       string `bson:"error,omitempty"`
}

// Service holds the registered providers and push handlers.
type Service struct {
	providers map[string]Provider
	handlers  map[string]PushHandler
	ops       *mongox.Store[opRecord]
}

// NewService creates an empty sync service.
func NewService(c *mongox.Client) *Service {
	return &Service{providers: map[string]Provider{}, handlers: map[string]PushHandler{},
		ops: mongox.NewStore[opRecord](c.DB, domain.ColSyncOps)}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	return mongox.EnsureIndexes(ctx, s.ops.Col(), mongox.Unique("userId", "opId"))
}

// Register adds a pull provider.
func (s *Service) Register(p Provider) { s.providers[p.Name()] = p }

// RegisterPush adds a handler for a push op type.
func (s *Service) RegisterPush(opType string, h PushHandler) { s.handlers[opType] = h }

// Collections lists the pullable collection names.
func (s *Service) Collections() []string {
	names := make([]string, 0, len(s.providers))
	for n := range s.providers {
		names = append(names, n)
	}
	sort.Strings(names)
	return names
}

// Pull returns the next batch of changes of a collection.
func (s *Service) Pull(ctx context.Context, p authctx.Principal, collection, cursor string, limit int) (*Page, error) {
	prov, ok := s.providers[collection]
	if !ok {
		return nil, apperr.NotFound("collection")
	}
	cur, err := ParseCursor(cursor)
	if err != nil {
		return nil, apperr.BadRequest(err.Error())
	}
	return prov.Pull(ctx, p, cur, limit)
}

// Push applies queued writes in order. Each op is idempotent per (user, opId):
// a retried op returns its stored result without being applied again.
func (s *Service) Push(ctx context.Context, p authctx.Principal, ops []PushOp) []PushResult {
	out := make([]PushResult, 0, len(ops))
	for _, op := range ops {
		out = append(out, s.applyOne(ctx, p, op))
	}
	return out
}

// applyOne runs one op with idempotency bookkeeping.
func (s *Service) applyOne(ctx context.Context, p authctx.Principal, op PushOp) PushResult {
	if op.OpID == "" {
		return PushResult{Status: "error", Code: "bad_request", Error: "opId is required"}
	}
	if prev, err := s.ops.FindOneOrNil(ctx, bson.M{"userId": p.UserID, "opId": op.OpID}); err == nil && prev != nil {
		return PushResult{OpID: op.OpID, Status: prev.Status, Code: prev.Code, Error: prev.Error}
	}
	h, ok := s.handlers[op.Type]
	res := PushResult{OpID: op.OpID, Status: "ok"}
	if !ok {
		res = PushResult{OpID: op.OpID, Status: "error", Code: "unknown_op", Error: "unsupported op type " + op.Type}
	} else if err := h(ctx, p, op.Payload); err != nil {
		res = PushResult{OpID: op.OpID, Status: "error", Code: "error", Error: err.Error()}
		if ae, isApp := apperr.As(err); isApp {
			res.Code = ae.Code
		}
	}
	// Permanent outcomes are stored; transient server errors may be retried.
	if res.Code != "internal" {
		logx.IfErr(s.ops.Insert(ctx, &opRecord{UserID: p.UserID, OpID: op.OpID, Status: res.Status, Code: res.Code, Error: res.Error}), "could not store the sync op result")
	}
	return res
}
