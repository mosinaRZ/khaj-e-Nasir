package users

import (
	"strings"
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

// maskNationalID keeps only the last four digits of a national ID.
func maskNationalID(id string) string {
	if len(id) <= 4 {
		return id
	}
	return strings.Repeat("*", len(id)-4) + id[len(id)-4:]
}

// ToAuditView is the projection of a user written to the audit trail: the
// national ID is masked and the birth date is reduced to its year, so the
// trail does not become a second, widely readable copy of personal data.
func ToAuditView(u domain.User) View {
	v := ToView(u, false)
	v.NationalID = maskNationalID(u.NationalID)
	if u.BirthDate != nil {
		y := time.Date(u.BirthDate.Year(), time.January, 1, 0, 0, 0, 0, time.UTC)
		v.BirthDate = &y
	}
	return v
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
