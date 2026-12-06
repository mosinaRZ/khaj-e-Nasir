package users

import (
	"time"

	"khajenasir-man/internal/domain"
)

// View is the API representation of a user. Sensitive fields (national ID,
// birth date) are only included when the caller may see them.
type View struct {
	ID         string            `json:"id"`
	FirstName  string            `json:"firstName"`
	LastName   string            `json:"lastName"`
	Kind       domain.UserKind   `json:"kind"`
	Status     domain.UserStatus `json:"status"`
	Title      string            `json:"title,omitempty"`
	Phone      string            `json:"phone,omitempty"`
	HasPhoto   bool              `json:"hasPhoto"`
	HasLogin   bool              `json:"hasLogin"`
	NationalID string            `json:"nationalId,omitempty"`
	BirthDate  *time.Time        `json:"birthDate,omitempty"`
	CreatedAt  time.Time         `json:"createdAt"`
	UpdatedAt  time.Time         `json:"updatedAt"`
}

// ToView converts a user to its API view, hiding sensitive fields unless
// sensitive is true.
func ToView(u domain.User, sensitive bool) View {
	v := View{
		ID: u.ID, FirstName: u.FirstName, LastName: u.LastName, Kind: u.Kind, Status: u.Status,
		Title: u.Title, Phone: u.Phone, HasPhoto: u.PhotoPath != "", HasLogin: u.HasLogin(),
		CreatedAt: u.CreatedAt, UpdatedAt: u.UpdatedAt,
	}
	if sensitive {
		v.NationalID, v.BirthDate = u.NationalID, u.BirthDate
	}
	return v
}
