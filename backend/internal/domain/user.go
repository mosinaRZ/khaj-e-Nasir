package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// UserKind classifies a person account at creation time.
type UserKind string

// User kinds.
const (
	KindStudent  UserKind = "student"
	KindGuardian UserKind = "guardian"
	KindStaff    UserKind = "staff"
)

// UserStatus is the lifecycle state of an account.
type UserStatus string

// User statuses.
const (
	UserPending  UserStatus = "pending"  // created, not yet activated by OTP
	UserActive   UserStatus = "active"   // can log in
	UserInactive UserStatus = "inactive" // soft-disabled, history preserved
)

// User is a person known to the institute. A student without an own phone
// number is a "profile without login" and is viewed through the guardian.
type User struct {
	mongox.Base `bson:",inline"`
	FirstName   string     `bson:"firstName" json:"firstName"`
	LastName    string     `bson:"lastName" json:"lastName"`
	NationalID  string     `bson:"nationalId,omitempty" json:"nationalId,omitempty"`
	Phone       string     `bson:"phone,omitempty" json:"phone,omitempty"`
	BirthDate   *time.Time `bson:"birthDate,omitempty" json:"birthDate,omitempty"`
	PhotoPath   string     `bson:"photoPath,omitempty" json:"photoPath,omitempty"`
	Kind        UserKind   `bson:"kind" json:"kind"`
	Status      UserStatus `bson:"status" json:"status"`
	Title       string     `bson:"title,omitempty" json:"title,omitempty"`
}

// FullName returns "first last".
func (u User) FullName() string { return u.FirstName + " " + u.LastName }

// HasLogin reports whether the user can authenticate (has a phone number).
func (u User) HasLogin() bool { return u.Phone != "" }

// Relation links a guardian account to a student profile.
type Relation struct {
	mongox.Base `bson:",inline"`
	GuardianID  string `bson:"guardianId" json:"guardianId"`
	StudentID   string `bson:"studentId" json:"studentId"`
}
