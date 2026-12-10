package mongox

import (
	"context"
	"errors"
	"fmt"
	"time"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo"
	"go.mongodb.org/mongo-driver/mongo/options"

	"khajenasir-man/internal/pkg/idgen"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
)

// Store is a typed repository over one collection. T must embed Base.
type Store[T any] struct {
	col  *mongo.Collection
	name string
}

// FindOpts are optional query modifiers.
type FindOpts struct {
	Sort       bson.D
	Skip       int64
	Limit      int64
	Projection bson.M
}

// Pagination bounds enforced by FindPage, whatever the HTTP layer passed in.
const (
	MaxPageLimit = 200
	MaxSkip      = 100000
)

// Page is a paginated result.
type Page[T any] struct {
	Items []T   `json:"items"`
	Total int64 `json:"total"`
	Page  int   `json:"page"`
	Limit int   `json:"limit"`
}

// NewStore creates a Store for the named collection.
func NewStore[T any](db *mongo.Database, name string) *Store[T] {
	return &Store[T]{col: db.Collection(name), name: name}
}

// Col exposes the raw collection for advanced operations.
func (s *Store[T]) Col() *mongo.Collection { return s.col }

// Live returns a copy of filter that excludes soft-deleted documents,
// unless the caller already constrained "deletedAt" explicitly.
func Live(filter bson.M) bson.M {
	out := bson.M{}
	for k, v := range filter {
		out[k] = v
	}
	if _, has := out["deletedAt"]; !has {
		out["deletedAt"] = nil
	}
	return out
}

// wrapDup converts a MongoDB duplicate-key error into a 409 Conflict with the
// stable code "duplicate"; any other error is returned unchanged.
func wrapDup(err error) error {
	if err != nil && mongo.IsDuplicateKeyError(err) {
		return apperr.Conflict("a record with the same unique value already exists").WithCode("duplicate")
	}
	return err
}

// prepare assigns ID, timestamps and version 1 to a new document.
func prepare[T any](doc *T, now time.Time) error {
	e, ok := any(doc).(Entity)
	if !ok {
		return fmt.Errorf("mongox: %T does not embed Base", doc)
	}
	m := e.Meta()
	if m.ID == "" {
		m.ID = idgen.New()
	}
	m.CreatedAt, m.UpdatedAt, m.Version = now, now, 1
	return nil
}

// Insert stores a new document, assigning ID, timestamps and version 1.
func (s *Store[T]) Insert(ctx context.Context, doc *T) error {
	if err := prepare(doc, timex.Now()); err != nil {
		return err
	}
	if _, err := s.col.InsertOne(ctx, doc); err != nil {
		return wrapDup(err)
	}
	return nil
}

// InsertMany stores several new documents in one round trip (all documents
// receive ID, timestamps and version 1). Run it inside a transaction when the
// batch must be all-or-nothing.
func (s *Store[T]) InsertMany(ctx context.Context, docs []*T) error {
	if len(docs) == 0 {
		return nil
	}
	now := timex.Now()
	items := make([]any, 0, len(docs))
	for _, d := range docs {
		if err := prepare(d, now); err != nil {
			return err
		}
		items = append(items, d)
	}
	if _, err := s.col.InsertMany(ctx, items); err != nil {
		return wrapDup(err)
	}
	return nil
}

// Get loads a live document by ID or returns a NotFound error.
func (s *Store[T]) Get(ctx context.Context, id string) (*T, error) {
	return s.FindOne(ctx, bson.M{"_id": id})
}

// FindOne returns the first live document matching filter or a NotFound error.
func (s *Store[T]) FindOne(ctx context.Context, filter bson.M) (*T, error) {
	out, err := s.FindOneOrNil(ctx, filter)
	if err != nil {
		return nil, err
	}
	if out == nil {
		return nil, apperr.NotFound(s.name)
	}
	return out, nil
}

// FindOneOrNil returns the first live document matching filter, or nil.
func (s *Store[T]) FindOneOrNil(ctx context.Context, filter bson.M) (*T, error) {
	var out T
	err := s.col.FindOne(ctx, Live(filter)).Decode(&out)
	if errors.Is(err, mongo.ErrNoDocuments) {
		return nil, nil
	}
	if err != nil {
		return nil, err
	}
	return &out, nil
}

// Find returns all live documents matching filter.
func (s *Store[T]) Find(ctx context.Context, filter bson.M, o FindOpts) ([]T, error) {
	fo := options.Find()
	if len(o.Sort) > 0 {
		fo.SetSort(o.Sort)
	}
	if o.Skip > 0 {
		fo.SetSkip(o.Skip)
	}
	if o.Limit > 0 {
		fo.SetLimit(o.Limit)
	}
	if o.Projection != nil {
		fo.SetProjection(o.Projection)
	}
	cur, err := s.col.Find(ctx, Live(filter), fo)
	if err != nil {
		return nil, err
	}
	var out []T
	if err := cur.All(ctx, &out); err != nil {
		return nil, err
	}
	if out == nil {
		out = []T{}
	}
	return out, nil
}

// GetMany loads live documents by a list of IDs (missing IDs are skipped).
func (s *Store[T]) GetMany(ctx context.Context, ids []string) ([]T, error) {
	if len(ids) == 0 {
		return []T{}, nil
	}
	return s.Find(ctx, bson.M{"_id": bson.M{"$in": ids}}, FindOpts{})
}

// FindPage returns one page of documents plus the total match count.
func (s *Store[T]) FindPage(ctx context.Context, filter bson.M, sort bson.D, page, limit int) (*Page[T], error) {
	if page < 1 {
		page = 1
	}
	if limit < 1 || limit > MaxPageLimit {
		limit = MaxPageLimit
	}
	if (page-1)*limit > MaxSkip {
		return nil, apperr.Validation("page is too deep; narrow the search with filters instead")
	}
	total, err := s.Count(ctx, filter)
	if err != nil {
		return nil, err
	}
	items, err := s.Find(ctx, filter, FindOpts{Sort: sort, Skip: int64((page - 1) * limit), Limit: int64(limit)})
	if err != nil {
		return nil, err
	}
	return &Page[T]{Items: items, Total: total, Page: page, Limit: limit}, nil
}

// Count returns the number of live documents matching filter.
func (s *Store[T]) Count(ctx context.Context, filter bson.M) (int64, error) {
	return s.col.CountDocuments(ctx, Live(filter))
}

// Exists reports whether at least one live document matches filter.
func (s *Store[T]) Exists(ctx context.Context, filter bson.M) (bool, error) {
	n, err := s.col.CountDocuments(ctx, Live(filter), options.Count().SetLimit(1))
	return n > 0, err
}

// Update sets fields on one document by ID, bumping updatedAt and version.
func (s *Store[T]) Update(ctx context.Context, id string, set bson.M) error {
	n, err := s.Raw(ctx, bson.M{"_id": id}, bson.M{"$set": set}, false)
	if err != nil {
		return err
	}
	if n == 0 {
		return apperr.NotFound(s.name)
	}
	return nil
}

// Raw applies an arbitrary update document; updatedAt and version are always
// maintained. It returns the number of matched documents.
func (s *Store[T]) Raw(ctx context.Context, filter bson.M, update bson.M, many bool) (int64, error) {
	set, _ := update["$set"].(bson.M)
	if set == nil {
		set = bson.M{}
	}
	set["updatedAt"] = timex.Now()
	update["$set"] = set
	inc, _ := update["$inc"].(bson.M)
	if inc == nil {
		inc = bson.M{}
	}
	inc["version"] = 1
	update["$inc"] = inc
	var res *mongo.UpdateResult
	var err error
	if many {
		res, err = s.col.UpdateMany(ctx, Live(filter), update)
	} else {
		res, err = s.col.UpdateOne(ctx, Live(filter), update)
	}
	if err != nil {
		return 0, wrapDup(err)
	}
	return res.MatchedCount, nil
}

// Save replaces a document using optimistic concurrency on Version.
func (s *Store[T]) Save(ctx context.Context, doc *T) error {
	e, ok := any(doc).(Entity)
	if !ok {
		return fmt.Errorf("mongox: %T does not embed Base", doc)
	}
	m := e.Meta()
	old := m.Version
	m.Version = old + 1
	m.UpdatedAt = timex.Now()
	res, err := s.col.ReplaceOne(ctx, bson.M{"_id": m.ID, "version": old}, doc)
	if err != nil {
		m.Version = old
		return wrapDup(err)
	}
	if res.MatchedCount == 0 {
		m.Version = old
		return apperr.Conflict("the record was modified by someone else").WithCode("version_conflict")
	}
	return nil
}

// SoftDelete marks a document as deleted (tombstone kept for sync and audit).
func (s *Store[T]) SoftDelete(ctx context.Context, id string) error {
	return s.Update(ctx, id, bson.M{"deletedAt": timex.Now()})
}

// Aggregate runs a pipeline and decodes all results into out (a slice pointer).
func (s *Store[T]) Aggregate(ctx context.Context, pipeline mongo.Pipeline, out any) error {
	cur, err := s.col.Aggregate(ctx, pipeline)
	if err != nil {
		return err
	}
	return cur.All(ctx, out)
}
