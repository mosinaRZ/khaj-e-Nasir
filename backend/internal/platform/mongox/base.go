package mongox

import "time"

// Base holds the fields shared by every persisted entity. It supports soft
// deletion (DeletedAt), optimistic concurrency (Version) and delta sync
// (UpdatedAt). Embed it with `bson:",inline"`.
type Base struct {
	ID        string     `bson:"_id" json:"id"`
	CreatedAt time.Time  `bson:"createdAt" json:"createdAt"`
	UpdatedAt time.Time  `bson:"updatedAt" json:"updatedAt"`
	DeletedAt *time.Time `bson:"deletedAt,omitempty" json:"deletedAt,omitempty"`
	Version   int64      `bson:"version" json:"version"`
	CreatedBy string     `bson:"createdBy,omitempty" json:"createdBy,omitempty"`
}

// Meta returns the embedded Base so generic code can reach it.
func (b *Base) Meta() *Base { return b }

// Entity is implemented by every type that embeds Base.
type Entity interface{ Meta() *Base }
