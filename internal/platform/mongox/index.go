package mongox

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo"
	"go.mongodb.org/mongo-driver/mongo/options"
)

// EnsureIndexes creates the given indexes on a collection (idempotent).
func EnsureIndexes(ctx context.Context, col *mongo.Collection, models ...mongo.IndexModel) error {
	if len(models) == 0 {
		return nil
	}
	_, err := col.Indexes().CreateMany(ctx, models)
	return err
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
