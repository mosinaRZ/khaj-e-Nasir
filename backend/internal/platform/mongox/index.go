package mongox

import (
	"context"
	"errors"
	"strings"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo"
	"go.mongodb.org/mongo-driver/mongo/options"
)

// liveSuffix marks the name of unique indexes created by UniqueLive.
const liveSuffix = "_live"

// Mongo error codes tolerated while dropping a legacy index.
const (
	codeNamespaceNotFound = 26
	codeIndexNotFound     = 27
)

// EnsureIndexes creates the given indexes on a collection (idempotent). For
// every index built with UniqueLive the legacy index over the same keys (which
// ignored soft deletion and therefore blocked re-use of deleted values) is
// dropped once its replacement exists.
func EnsureIndexes(ctx context.Context, col *mongo.Collection, models ...mongo.IndexModel) error {
	if len(models) == 0 {
		return nil
	}
	if _, err := col.Indexes().CreateMany(ctx, models); err != nil {
		return err
	}
	for _, m := range models {
		if m.Options == nil || m.Options.Name == nil || !strings.HasSuffix(*m.Options.Name, liveSuffix) {
			continue
		}
		legacy := strings.TrimSuffix(*m.Options.Name, liveSuffix)
		// DropOne returns (bson.Raw, error); only the error matters here
		if _, err := col.Indexes().DropOne(ctx, legacy); err != nil && !isMissingIndex(err) {
			return err
		}
	}
	return nil
}

// isMissingIndex reports whether err only says the index (or collection) does not exist.
func isMissingIndex(err error) bool {
	var ce mongo.CommandError
	if errors.As(err, &ce) {
		return ce.Code == codeIndexNotFound || ce.Code == codeNamespaceNotFound
	}
	return false
}

// indexName returns the default MongoDB name of an index over keys
// ("guardianId_1_studentId_1", a "-" prefix meaning descending).
func indexName(keys []string) string {
	parts := make([]string, 0, len(keys))
	for _, k := range keys {
		dir := "1"
		if strings.HasPrefix(k, "-") {
			dir = "-1"
			k = k[1:]
		}
		parts = append(parts, k+"_"+dir)
	}
	return strings.Join(parts, "_")
}

// keyDoc turns field names into an index key document; a "-" prefix means descending.
func keyDoc(keys []string) bson.D {
	d := bson.D{}
	for _, k := range keys {
		dir := 1
		if strings.HasPrefix(k, "-") {
			dir = -1
			k = k[1:]
		}
		d = append(d, bson.E{Key: k, Value: dir})
	}
	return d
}

// Idx builds a plain compound index.
func Idx(keys ...string) mongo.IndexModel { return mongo.IndexModel{Keys: keyDoc(keys)} }

// Unique builds a unique compound index.
func Unique(keys ...string) mongo.IndexModel {
	return mongo.IndexModel{Keys: keyDoc(keys), Options: options.Index().SetUnique(true)}
}

// UniqueLive builds a unique compound index that cooperates with soft
// deletion: "deletedAt" is part of the key, so live documents (which have no
// deletedAt) still collide with each other while a tombstone never blocks
// creating the same values again. Use it for every unique index of a
// collection whose documents are soft-deleted.
func UniqueLive(keys ...string) mongo.IndexModel {
	all := append(append([]string{}, keys...), "deletedAt")
	return mongo.IndexModel{
		Keys:    keyDoc(all),
		Options: options.Index().SetUnique(true).SetName(indexName(keys) + liveSuffix),
	}
}

// UniqueString builds a unique index that only applies to documents where the
// field is a string (so documents without the field never collide).
func UniqueString(key string) mongo.IndexModel {
	return mongo.IndexModel{
		Keys: keyDoc([]string{key}),
		Options: options.Index().SetUnique(true).
			SetPartialFilterExpression(bson.M{key: bson.M{"$type": "string"}}),
	}
}

// TTL builds a TTL index that removes documents after the date in key + seconds.
func TTL(key string, seconds int32) mongo.IndexModel {
	return mongo.IndexModel{Keys: keyDoc([]string{key}), Options: options.Index().SetExpireAfterSeconds(seconds)}
}
