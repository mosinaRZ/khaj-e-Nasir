// Package datasync implements delta synchronization for the offline-first
// clients: the server is authoritative, clients pull changes per collection
// with an (updatedAt, id) cursor, receive tombstones for soft-deleted
// records, and push queued writes (attendance) with idempotency keys.
package datasync

import (
	"context"
	"fmt"
	"strconv"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo"
	"go.mongodb.org/mongo-driver/mongo/options"

	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/mongox"
)

// Cursor is the position of a client in one collection's change feed.
type Cursor struct {
	At time.Time
	ID string
}

// Encode renders the cursor as "unixMilli:id" ("" for the zero cursor).
func (c Cursor) Encode() string {
	if c.At.IsZero() {
		return ""
	}
	return fmt.Sprintf("%d:%s", c.At.UnixMilli(), c.ID)
}

// ParseCursor parses an encoded cursor (empty = from the beginning).
func ParseCursor(s string) (Cursor, error) {
	if s == "" {
		return Cursor{}, nil
	}
	i := strings.IndexByte(s, ':')
	if i < 0 {
		return Cursor{}, fmt.Errorf("invalid cursor")
	}
	ms, err := strconv.ParseInt(s[:i], 10, 64)
	if err != nil {
		return Cursor{}, fmt.Errorf("invalid cursor")
	}
	return Cursor{At: time.UnixMilli(ms).UTC(), ID: s[i+1:]}, nil
}

// Change is one record change delivered to a client.
type Change struct {
	Op        string    `json:"op"` // upsert | delete
	ID        string    `json:"id"`
	UpdatedAt time.Time `json:"updatedAt"`
	Data      any       `json:"data,omitempty"`
}

// Page is one batch of changes plus the cursor to continue from.
type Page struct {
	Collection string   `json:"collection"`
	Changes    []Change `json:"changes"`
	NextCursor string   `json:"nextCursor"`
	HasMore    bool     `json:"hasMore"`
}

// Provider produces the change feed of one collection for a principal.
type Provider interface {
	Name() string
	Pull(ctx context.Context, p authctx.Principal, cur Cursor, limit int) (*Page, error)
}

// ScopeFunc returns the extra filter that restricts a collection to the
// records the principal may see (nil = no restriction).
type ScopeFunc func(ctx context.Context, p authctx.Principal) (bson.M, error)

// StoreProvider is a generic provider backed by a mongox collection of T.
type StoreProvider[T any] struct {
	name  string
	col   *mongo.Collection
	scope ScopeFunc
}

// NewStoreProvider creates a provider for a collection with a scope rule.
func NewStoreProvider[T any](name string, col *mongo.Collection, scope ScopeFunc) *StoreProvider[T] {
	return &StoreProvider[T]{name: name, col: col, scope: scope}
}

// Name returns the collection name clients use.
func (p *StoreProvider[T]) Name() string { return p.name }

// Pull returns up to limit changes after the cursor, tombstones included.
func (p *StoreProvider[T]) Pull(ctx context.Context, pr authctx.Principal, cur Cursor, limit int) (*Page, error) {
	filter := bson.M{}
	if p.scope != nil {
		f, err := p.scope(ctx, pr)
		if err != nil {
			return nil, err
		}
		for k, v := range f {
			filter[k] = v
		}
	}
	if !cur.At.IsZero() {
		after := bson.M{"$or": []bson.M{
			{"updatedAt": bson.M{"$gt": cur.At}},
			{"updatedAt": cur.At, "_id": bson.M{"$gt": cur.ID}},
		}}
		if existing, ok := filter["$and"].([]bson.M); ok {
			filter["$and"] = append(existing, after)
		} else {
			filter["$and"] = []bson.M{after}
		}
	}
	opts := options.Find().SetSort(bson.D{{Key: "updatedAt", Value: 1}, {Key: "_id", Value: 1}}).SetLimit(int64(limit + 1))
	c, err := p.col.Find(ctx, filter, opts)
	if err != nil {
		return nil, err
	}
	var docs []T
	if err := c.All(ctx, &docs); err != nil {
		return nil, err
	}
	return p.page(docs, cur, limit), nil
}

// page converts documents into a Page and computes the next cursor.
func (p *StoreProvider[T]) page(docs []T, cur Cursor, limit int) *Page {
	pg := &Page{Collection: p.name, Changes: []Change{}}
	if len(docs) > limit {
		pg.HasMore = true
		docs = docs[:limit]
	}
	last := cur
	for i := range docs {
		e, ok := any(&docs[i]).(mongox.Entity)
		if !ok {
			continue
		}
		m := e.Meta()
		ch := Change{ID: m.ID, UpdatedAt: m.UpdatedAt}
		if m.DeletedAt != nil {
			ch.Op = "delete"
		} else {
			ch.Op, ch.Data = "upsert", docs[i]
		}
		pg.Changes = append(pg.Changes, ch)
		last = Cursor{At: m.UpdatedAt, ID: m.ID}
	}
	pg.NextCursor = last.Encode()
	return pg
}
