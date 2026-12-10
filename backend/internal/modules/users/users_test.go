package users

import (
	"testing"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
)

// validNID is a syntactically valid Iranian national ID (also used by `make seed`).
const validNID = "0499370899"

// TestBuildValidation exercises the create-user rules that need no database.
func TestBuildValidation(t *testing.T) {
	s := &Service{}
	good := CreateInput{FirstName: " Ali ", LastName: "Rezaei", NationalID: validNID, Phone: "09120000000", Kind: domain.KindStaff}
	u, err := s.build(good, "admin")
	if err != nil {
		t.Fatal(err)
	}
	if u.FirstName != "Ali" || u.Status != domain.UserPending || u.CreatedBy != "admin" {
		t.Errorf("unexpected user %+v", u)
	}
	student := CreateInput{FirstName: "Sara", LastName: "K", NationalID: validNID, Kind: domain.KindStudent}
	if u, err := s.build(student, "a"); err != nil || u.Status != domain.UserActive {
		t.Errorf("a student without a phone is an active profile: %v %+v", err, u)
	}
	bad := map[string]CreateInput{
		"no name":              {LastName: "x", NationalID: validNID, Phone: "09120000000", Kind: domain.KindStaff},
		"bad kind":             {FirstName: "a", LastName: "b", NationalID: validNID, Phone: "09120000000", Kind: "boss"},
		"bad national id":      {FirstName: "a", LastName: "b", NationalID: "1234567890", Phone: "09120000000", Kind: domain.KindStaff},
		"staff without phone":  {FirstName: "a", LastName: "b", NationalID: validNID, Kind: domain.KindStaff},
		"invalid phone":        {FirstName: "a", LastName: "b", NationalID: validNID, Phone: "123", Kind: domain.KindStaff},
		"invalid birth date":   {FirstName: "a", LastName: "b", NationalID: validNID, Phone: "09120000000", Kind: domain.KindStaff, BirthDate: "yesterday"},
		"guardian w/o phone":   {FirstName: "a", LastName: "b", NationalID: validNID, Kind: domain.KindGuardian},
	}
	for name, in := range bad {
		if _, err := s.build(in, "a"); err == nil {
			t.Errorf("%s: expected a validation error", name)
		} else if ae, ok := apperr.As(err); !ok || ae.Status != 422 {
			t.Errorf("%s: expected 422, got %v", name, err)
		}
	}
}

// TestMaskNationalID keeps the last four digits.
func TestMaskNationalID(t *testing.T) {
	if got := maskNationalID(validNID); got != "******0899" {
		t.Errorf("got %q", got)
	}
	if got := maskNationalID("123"); got != "123" {
		t.Errorf("short IDs are returned as is, got %q", got)
	}
}

// TestAuditViewHidesPersonalData ensures the audit trail never stores a full
// national ID or an exact birth date.
func TestAuditViewHidesPersonalData(t *testing.T) {
	bd := time.Date(1990, time.March, 21, 10, 0, 0, 0, time.UTC)
	u := domain.User{FirstName: "A", LastName: "B", NationalID: validNID, BirthDate: &bd, Phone: "09120000000", Kind: domain.KindStaff}
	u.ID = "u1"
	v := ToAuditView(u)
	if v.NationalID == validNID || v.NationalID != "******0899" {
		t.Errorf("national ID not masked: %q", v.NationalID)
	}
	if v.BirthDate == nil || v.BirthDate.Month() != time.January || v.BirthDate.Day() != 1 || v.BirthDate.Year() != 1990 {
		t.Errorf("birth date not reduced to its year: %v", v.BirthDate)
	}
	plain := ToView(u, false)
	if plain.NationalID != "" || plain.BirthDate != nil {
		t.Error("ToView(false) must hide sensitive fields")
	}
	full := ToView(u, true)
	if full.NationalID != validNID || full.BirthDate == nil {
		t.Error("ToView(true) must include sensitive fields")
	}
}
