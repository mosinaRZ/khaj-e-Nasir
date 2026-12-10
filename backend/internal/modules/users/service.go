// Package users manages people (students, guardians, staff) and the
// guardian-student relation. Accounts are only created by authorized staff;
// users can never edit their own data.
package users

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/nationalid"
	"khajenasir-man/internal/pkg/persian"
	"khajenasir-man/internal/pkg/phone"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/mongox"
)

// Service implements user and relation business logic.
type Service struct {
	client *mongox.Client
	users  *mongox.Store[domain.User]
	rels   *mongox.Store[domain.Relation]
	enrs   *mongox.Store[domain.Enrollment]
	bus    *events.Bus
}

// CreateInput is the data needed to create a person.
type CreateInput struct {
	FirstName   string          `json:"firstName"`
	LastName    string          `json:"lastName"`
	NationalID  string          `json:"nationalId"`
	Phone       string          `json:"phone"`
	BirthDate   string          `json:"birthDate"` // YYYY-MM-DD (optional)
	Kind        domain.UserKind `json:"kind"`
	Title       string          `json:"title"`
	ParentPhone string          `json:"parentPhone"`
}

// NewService creates the users service.
func NewService(c *mongox.Client, bus *events.Bus) *Service {
	return &Service{
		client: c,
		users:  mongox.NewStore[domain.User](c.DB, domain.ColUsers),
		rels:   mongox.NewStore[domain.Relation](c.DB, domain.ColRelations),
		enrs:   mongox.NewStore[domain.Enrollment](c.DB, domain.ColEnrollments),
		bus:    bus,
	}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.users.Col(),
		mongox.UniqueString("phone"), mongox.UniqueString("nationalId"),
		mongox.Idx("kind", "status"), mongox.Idx("lastName", "firstName")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.rels.Col(), mongox.UniqueLive("guardianId", "studentId"), mongox.Idx("studentId"))
}

// Create validates and stores a person. A student with a parent phone is
// linked to the existing guardian account with that phone.
func (s *Service) Create(ctx context.Context, in CreateInput, by string) (*domain.User, error) {
	u, err := s.build(in, by)
	if err != nil {
		return nil, err
	}
	guardianID := ""
	if u.Kind == domain.KindStudent && in.ParentPhone != "" {
		if guardianID, err = s.resolveGuardian(ctx, in.ParentPhone); err != nil {
			return nil, err
		}
	}
	// The user and the guardian link are written atomically: a failure while
	// linking must not leave a student without the guardian that was requested.
	err = s.client.WithTx(ctx, func(ctx context.Context) error {
		if err := s.users.Insert(ctx, u); err != nil {
			return err
		}
		if guardianID == "" {
			return nil
		}
		return s.AddChild(ctx, guardianID, u.ID, by)
	})
	if err != nil {
		return nil, err
	}
	s.bus.Publish(ctx, events.TopicUserCreated, events.UserCreated{UserID: u.ID, Kind: string(u.Kind)})
	return u, nil
}

// build validates the input and returns an unsaved user.
func (s *Service) build(in CreateInput, by string) (*domain.User, error) {
	in.FirstName, in.LastName = strings.TrimSpace(in.FirstName), strings.TrimSpace(in.LastName)
	if in.FirstName == "" || in.LastName == "" {
		return nil, apperr.Validation("firstName and lastName are required")
	}
	switch in.Kind {
	case domain.KindStudent, domain.KindGuardian, domain.KindStaff:
	default:
		return nil, apperr.Validation("kind must be student, guardian or staff")
	}
	nid := persian.ToASCIIDigits(strings.TrimSpace(in.NationalID))
	if !nationalid.Valid(nid) {
		return nil, apperr.Validation("nationalId is not a valid Iranian national ID")
	}
	u := &domain.User{FirstName: in.FirstName, LastName: in.LastName, NationalID: nid,
		Kind: in.Kind, Title: in.Title, Status: domain.UserActive}
	u.CreatedBy = by
	if in.Phone != "" {
		p, err := phone.Normalize(in.Phone)
		if err != nil {
			return nil, apperr.Validation("phone: " + err.Error())
		}
		u.Phone, u.Status = p, domain.UserPending
	} else if in.Kind != domain.KindStudent {
		return nil, apperr.Validation("phone is required for guardians and staff")
	}
	if in.BirthDate != "" {
		bd, err := timex.ParseDate(in.BirthDate)
		if err != nil {
			return nil, apperr.Validation("birthDate must be YYYY-MM-DD")
		}
		u.BirthDate = &bd
	}
	return u, nil
}

// resolveGuardian returns the ID of the guardian account with the given phone.
func (s *Service) resolveGuardian(ctx context.Context, parentPhone string) (string, error) {
	p, err := phone.Normalize(parentPhone)
	if err != nil {
		return "", apperr.Validation("parentPhone: " + err.Error())
	}
	g, err := s.users.FindOneOrNil(ctx, bson.M{"phone": p})
	if err != nil {
		return "", err
	}
	if g == nil {
		return "", apperr.Validation("no guardian account exists for parentPhone; create the guardian first")
	}
	if g.Kind != domain.KindGuardian {
		return "", apperr.Conflict("the parent phone belongs to a non-guardian account")
	}
	return g.ID, nil
}

// Get returns one user.
func (s *Service) Get(ctx context.Context, id string) (*domain.User, error) {
	return s.users.Get(ctx, id)
}

// GetMany returns users by ID.
func (s *Service) GetMany(ctx context.Context, ids []string) ([]domain.User, error) {
	return s.users.GetMany(ctx, ids)
}

// ByPhone returns the user with the given (normalized) phone, or nil.
func (s *Service) ByPhone(ctx context.Context, p string) (*domain.User, error) {
	return s.users.FindOneOrNil(ctx, bson.M{"phone": p})
}

// DisplayNames maps user IDs to "first last" names.
func (s *Service) DisplayNames(ctx context.Context, ids []string) (map[string]string, error) {
	list, err := s.users.GetMany(ctx, ids)
	if err != nil {
		return nil, err
	}
	out := make(map[string]string, len(list))
	for _, u := range list {
		out[u.ID] = u.FullName()
	}
	return out, nil
}

// Update applies a partial update (normalizing and validating each field).
// A changed phone number ends every session of the account, because the new
// number may belong to somebody else than the person who logged in before.
// A duplicate phone number or national ID is reported as 409 Conflict.
func (s *Service) Update(ctx context.Context, id string, set bson.M) (*domain.User, error) {
	before, err := s.users.Get(ctx, id)
	if err != nil {
		return nil, err
	}
	for _, k := range []string{"firstName", "lastName"} {
		if v, ok := set[k].(string); ok {
			v = strings.TrimSpace(v)
			if v == "" {
				return nil, apperr.Validation(k + " cannot be empty")
			}
			set[k] = v
		}
	}
	phoneChanged := false
	if v, ok := set["phone"].(string); ok {
		p, err := phone.Normalize(v)
		if err != nil {
			return nil, apperr.Validation("phone: " + err.Error())
		}
		set["phone"] = p
		phoneChanged = p != before.Phone
	}
	if v, ok := set["nationalId"].(string); ok {
		nid := persian.ToASCIIDigits(strings.TrimSpace(v))
		if !nationalid.Valid(nid) {
			return nil, apperr.Validation("nationalId is not valid")
		}
		set["nationalId"] = nid
	}
	if err := s.users.Update(ctx, id, set); err != nil {
		return nil, err
	}
	if phoneChanged {
		s.bus.Publish(ctx, events.TopicUserPhoneChanged, events.UserPhoneChanged{UserID: id})
	}
	return s.users.Get(ctx, id)
}

// SetStatus activates or deactivates an account.
func (s *Service) SetStatus(ctx context.Context, id string, status domain.UserStatus) error {
	if err := s.users.Update(ctx, id, bson.M{"status": status}); err != nil {
		return err
	}
	if status == domain.UserInactive {
		s.bus.Publish(ctx, events.TopicUserDeactivated, events.UserDeactivated{UserID: id})
	}
	return nil
}

// SetPhoto stores the relative photo path of a user.
func (s *Service) SetPhoto(ctx context.Context, id, rel string) error {
	return s.users.Update(ctx, id, bson.M{"photoPath": rel})
}
