package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// Conversation is a direct chat thread between two people.
type Conversation struct {
	mongox.Base    `bson:",inline"`
	ParticipantIDs []string  `bson:"participantIds" json:"participantIds"`
	OnBehalfOf     string    `bson:"onBehalfOf,omitempty" json:"onBehalfOf,omitempty"`
	LastMessageAt  time.Time `bson:"lastMessageAt" json:"lastMessageAt"`
	LastPreview    string    `bson:"lastPreview,omitempty" json:"lastPreview,omitempty"`
	LastSenderID   string    `bson:"lastSenderId,omitempty" json:"lastSenderId,omitempty"`
}

// Message is one chat message.
type Message struct {
	mongox.Base    `bson:",inline"`
	ConversationID string `bson:"conversationId" json:"conversationId"`
	SenderID       string `bson:"senderId" json:"senderId"`
	OnBehalfOf     string `bson:"onBehalfOf,omitempty" json:"onBehalfOf,omitempty"`
	Body           string `bson:"body" json:"body"`
}

// ConversationRead stores a user's read marker for unread counters.
type ConversationRead struct {
	mongox.Base    `bson:",inline"`
	ConversationID string    `bson:"conversationId" json:"conversationId"`
	UserID         string    `bson:"userId" json:"userId"`
	LastReadAt     time.Time `bson:"lastReadAt" json:"lastReadAt"`
}

// Announcement is a one-way notice to the institute or to one course.
type Announcement struct {
	mongox.Base `bson:",inline"`
	Title       string     `bson:"title" json:"title"`
	Body        string     `bson:"body" json:"body"`
	ScopeKind   string     `bson:"scopeKind" json:"scopeKind"` // org | course
	CourseID    string     `bson:"courseId,omitempty" json:"courseId,omitempty"`
	Pinned      bool       `bson:"pinned" json:"pinned"`
	PublishAt   time.Time  `bson:"publishAt" json:"publishAt"`
	ExpiresAt   *time.Time `bson:"expiresAt,omitempty" json:"expiresAt,omitempty"`
}

// Ad is a course poster shown on the home page with a contact number.
type Ad struct {
	mongox.Base  `bson:",inline"`
	Title        string     `bson:"title" json:"title"`
	Subtitle     string     `bson:"subtitle,omitempty" json:"subtitle,omitempty"`
	ImagePath    string     `bson:"imagePath,omitempty" json:"imagePath,omitempty"`
	ContactPhone string     `bson:"contactPhone" json:"contactPhone"`
	CourseID     string     `bson:"courseId,omitempty" json:"courseId,omitempty"`
	Active       bool       `bson:"active" json:"active"`
	From         *time.Time `bson:"from,omitempty" json:"from,omitempty"`
	To           *time.Time `bson:"to,omitempty" json:"to,omitempty"`
	Order        int        `bson:"order" json:"order"`
}

// Notification is an in-app notification addressed to one user.
type Notification struct {
	mongox.Base `bson:",inline"`
	UserID      string         `bson:"userId" json:"userId"`
	Type        string         `bson:"type" json:"type"`
	Title       string         `bson:"title" json:"title"`
	Body        string         `bson:"body,omitempty" json:"body,omitempty"`
	Data        map[string]any `bson:"data,omitempty" json:"data,omitempty"`
	ReadAt      *time.Time     `bson:"readAt,omitempty" json:"readAt,omitempty"`
}
