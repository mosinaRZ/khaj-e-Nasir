package mongox

import (
	"errors"
	"testing"
	"time"

	"go.mongodb.org/mongo-driver/bson"
	"go.mongodb.org/mongo-driver/mongo"

	"khajenasir-man/internal/platform/apperr"
)

// sample is a minimal entity for the tests.
type sample struct {
	Base `bson:",inline"`
	Name string `bson:"name"`
}

// TestLive adds the soft-delete filter without touching the caller's map and
// respects an explicit deletedAt constraint.
func TestLive(t *testing.T) {
	in := bson.M{"a": 1}
	out := Live(in)
	if v, ok := out["deletedAt"]; !ok || v != nil {
		t.Errorf("deletedAt: nil filter missing: %v", out)
	}
	if _, ok := in["deletedAt"]; ok {
		t.Error("the input map was modified")
	}
	explicit := Live(bson.M{"deletedAt": bson.M{"$ne": nil}})
	if _, ok := explicit["deletedAt"].(bson.M); !ok {
		t.Error("an explicit deletedAt constraint must be kept")
	}
}

// TestIndexName matches MongoDB's default index naming.
func TestIndexName(t *testing.T) {
	if got := indexName([]string{"guardianId", "studentId"}); got != "guardianId_1_studentId_1" {
		t.Errorf("got %q", got)
	}
	if got := indexName([]string{"a", "-b"}); got != "a_1_b_-1" {
		t.Errorf("got %q", got)
	}
}

// TestUniqueLive checks the soft-delete aware unique index definition.
func TestUniqueLive(t *testing.T) {
	m := UniqueLive("guardianId", "studentId")
	if m.Options == nil || m.Options.Unique == nil || !*m.Options.Unique {
		t.Fatal("the index must be unique")
	}
	if m.Options.Name == nil || *m.Options.Name != "guardianId_1_studentId_1_live" {
		t.Fatalf("unexpected name %v", m.Options.Name)
	}
	keys, ok := m.Keys.(bson.D)
	if !ok || len(keys) != 3 || keys[2].Key != "deletedAt" {
		t.Fatalf("deletedAt must be the last key: %v", m.Keys)
	}
	// the legacy index EnsureIndexes drops is named like the default index of the plain keys
	if legacy := (*m.Options.Name)[:len(*m.Options.Name)-len(liveSuffix)]; legacy != indexName([]string{"guardianId", "studentId"}) {
		t.Errorf("legacy name mismatch: %q", legacy)
	}
}

// TestWrapDup converts duplicate-key errors only.
func TestWrapDup(t *testing.T) {
	if wrapDup(nil) != nil {
		t.Error("nil must stay nil")
	}
	other := errors.New("boom")
	if wrapDup(other) != other {
		t.Error("other errors must be returned unchanged")
	}
	dup := mongo.WriteException{WriteErrors: mongo.WriteErrors{{Code: 11000, Message: "E11000 duplicate key"}}}
	err := wrapDup(dup)
	ae, ok := apperr.As(err)
	if !ok || ae.Status != 409 || ae.Code != "duplicate" {
		t.Fatalf("expected a 409 duplicate error, got %v", err)
	}
}

// TestPrepare assigns identity, timestamps and the first version.
func TestPrepare(t *testing.T) {
	s := &sample{Name: "x"}
	now := time.Now()
	if err := prepare(s, now); err != nil {
		t.Fatal(err)
	}
	if s.ID == "" || s.Version != 1 || !s.CreatedAt.Equal(now) || !s.UpdatedAt.Equal(now) {
		t.Errorf("unexpected meta: %+v", s.Base)
	}
	id := s.ID
	if err := prepare(s, now); err != nil || s.ID != id {
		t.Error("an existing ID must be kept")
	}
}

// TestKeyDoc builds ascending and descending keys.
func TestKeyDoc(t *testing.T) {
	d := keyDoc([]string{"a", "-b"})
	if len(d) != 2 || d[0].Value != 1 || d[1].Key != "b" || d[1].Value != -1 {
		t.Errorf("got %v", d)
	}
}
