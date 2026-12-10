// Package ads manages the course posters shown on the home page. There is no
// online enrollment: each poster carries a contact number and enrollment is
// done in person.
package ads

import (
	"context"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/phone"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// Service implements poster logic.
type Service struct {
	store *mongox.Store[domain.Ad]
}

// Input is the payload to create an ad.
type Input struct {
	Title        string     `json:"title"`
	Subtitle     string     `json:"subtitle"`
	ContactPhone string     `json:"contactPhone"`
	CourseID     string     `json:"courseId"`
	From         *time.Time `json:"from"`
	To           *time.Time `json:"to"`
	Order        int        `json:"order"`
}

// NewService creates the ads service.
func NewService(c *mongox.Client) *Service {
	return &Service{store: mongox.NewStore[domain.Ad](c.DB, domain.ColAds)}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	return mongox.EnsureIndexes(ctx, s.store.Col(), mongox.Idx("active", "order"))
}

// normalizePhone accepts mobile numbers and landlines (digits, +, - and spaces).
func normalizePhone(p string) (string, error) {
	if m, err := phone.Normalize(p); err == nil {
		return m, nil
	}
	clean := strings.NewReplacer(" ", "", "-", "", "(", "", ")", "").Replace(strings.TrimSpace(p))
	if len(clean) < 6 || len(clean) > 15 {
		return "", apperr.Validation("contactPhone is not a valid phone number")
	}
	return clean, nil
}

// Create validates and stores an ad (active by default).
func (s *Service) Create(ctx context.Context, in Input, by string) (*domain.Ad, error) {
	if strings.TrimSpace(in.Title) == "" {
		return nil, apperr.Validation("title is required")
	}
	p, err := normalizePhone(in.ContactPhone)
	if err != nil {
		return nil, err
	}
	a := &domain.Ad{Title: strings.TrimSpace(in.Title), Subtitle: in.Subtitle, ContactPhone: p, CourseID: in.CourseID, Active: true, Order: in.Order}
	if in.From != nil {
		f := in.From.UTC()
		a.From = &f
	}
	if in.To != nil {
		t := in.To.UTC()
		a.To = &t
	}
	a.CreatedBy = by
	if err := s.store.Insert(ctx, a); err != nil {
		return nil, err
	}
	return a, nil
}

// Get returns one ad.
func (s *Service) Get(ctx context.Context, id string) (*domain.Ad, error) { return s.store.Get(ctx, id) }

// Update applies a partial update (phone numbers are normalized).
func (s *Service) Update(ctx context.Context, id string, set bson.M) (*domain.Ad, error) {
	if v, ok := set["contactPhone"].(string); ok {
		p, err := normalizePhone(v)
		if err != nil {
			return nil, err
		}
		set["contactPhone"] = p
	}
	if err := s.store.Update(ctx, id, set); err != nil {
		return nil, err
	}
	return s.store.Get(ctx, id)
}

// SetImage stores the poster image path.
func (s *Service) SetImage(ctx context.Context, id, rel string) error {
	return s.store.Update(ctx, id, bson.M{"imagePath": rel})
}

// Delete soft-deletes an ad.
func (s *Service) Delete(ctx context.Context, id string) error { return s.store.SoftDelete(ctx, id) }

// ListAll returns every ad for management.
func (s *Service) ListAll(ctx context.Context) ([]domain.Ad, error) {
	return s.store.Find(ctx, bson.M{}, mongox.FindOpts{Sort: bson.D{{Key: "order", Value: 1}, {Key: "createdAt", Value: -1}}})
}

// ListPublic returns the ads that are active and inside their date window.
func (s *Service) ListPublic(ctx context.Context) ([]domain.Ad, error) {
	now := timex.Now()
	q := bson.M{"active": true, "$and": []bson.M{
		{"$or": []bson.M{{"from": nil}, {"from": bson.M{"$lte": now}}}},
		{"$or": []bson.M{{"to": nil}, {"to": bson.M{"$gt": now}}}},
	}}
	return s.store.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "order", Value: 1}}, Limit: 50})
}
