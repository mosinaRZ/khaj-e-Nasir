package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// Credential stores login secrets for a user (document ID == user ID).
type Credential struct {
	mongox.Base    `bson:",inline"`
	PasswordHash   string     `bson:"passwordHash,omitempty" json:"-"`
	FailedAttempts int        `bson:"failedAttempts" json:"-"`
	LockedUntil    *time.Time `bson:"lockedUntil,omitempty" json:"lockedUntil,omitempty"`
	ActivatedAt    *time.Time `bson:"activatedAt,omitempty" json:"activatedAt,omitempty"`
}

// OTP is a one-time code sent by SMS; only its hash is stored.
type OTP struct {
	mongox.Base `bson:",inline"`
	Phone       string     `bson:"phone" json:"phone"`
	Purpose     string     `bson:"purpose" json:"purpose"`
	CodeHash    string     `bson:"codeHash" json:"-"`
	ExpiresAt   time.Time  `bson:"expiresAt" json:"expiresAt"`
	PurgeAt     time.Time  `bson:"purgeAt" json:"-"`
	Attempts    int        `bson:"attempts" json:"-"`
	UsedAt      *time.Time `bson:"usedAt,omitempty" json:"-"`
}

// OTP purposes.
const (
	OTPActivate      = "activate"
	OTPLogin         = "login"
	OTPReset         = "reset"
	OTPDeviceReplace = "device_replace"
)

// AuthSession is one logged-in device of a user. RefreshExpiresAt is when the
// current refresh token stops being accepted; every rotation moves it forward
// by the configured refresh TTL.
type AuthSession struct {
	mongox.Base      `bson:",inline"`
	UserID           string     `bson:"userId" json:"userId"`
	DeviceName       string     `bson:"deviceName" json:"deviceName"`
	Platform         string     `bson:"platform" json:"platform"`
	AppVersion       string     `bson:"appVersion,omitempty" json:"appVersion,omitempty"`
	IP               string     `bson:"ip,omitempty" json:"ip,omitempty"`
	UserAgent        string     `bson:"userAgent,omitempty" json:"userAgent,omitempty"`
	RefreshHash      string     `bson:"refreshHash" json:"-"`
	PrevRefreshHash  string     `bson:"prevRefreshHash,omitempty" json:"-"`
	RefreshExpiresAt time.Time  `bson:"refreshExpiresAt,omitempty" json:"-"`
	LastSeenAt       time.Time  `bson:"lastSeenAt" json:"lastSeenAt"`
	RevokedAt        *time.Time `bson:"revokedAt,omitempty" json:"revokedAt,omitempty"`
	RevokedReason    string     `bson:"revokedReason,omitempty" json:"revokedReason,omitempty"`
}

// LoginEvent records one login attempt for the security dashboard.
type LoginEvent struct {
	mongox.Base `bson:",inline"`
	UserID      string `bson:"userId,omitempty" json:"userId,omitempty"`
	Phone       string `bson:"phone" json:"phone"`
	Success     bool   `bson:"success" json:"success"`
	Reason      string `bson:"reason,omitempty" json:"reason,omitempty"`
	IP          string `bson:"ip,omitempty" json:"ip,omitempty"`
	UserAgent   string `bson:"userAgent,omitempty" json:"userAgent,omitempty"`
	Unusual     bool   `bson:"unusual" json:"unusual"`
}
