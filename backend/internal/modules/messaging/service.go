// Package messaging implements simple chat conversations (not a ticket
// workflow). Staff may start a conversation with anyone; students and
// guardians may only write to teachers and managers. A guardian can write on
// behalf of a child, which is recorded on the conversation.
package messaging

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/logx"
	"khajenasir-man/internal/platform/mongox"
)

// Directory reads users (implemented by users).
type Directory interface {
	Get(ctx context.Context, id string) (*domain.User, error)
	DisplayNames(ctx context.Context, ids []string) (map[string]string, error)
	IsGuardianOf(ctx context.Context, guardianID, studentID string) bool
}

// RoleChecker answers role questions (implemented by rbac).
type RoleChecker interface {
	HasRole(ctx context.Context, userID string, keys ...string) (bool, error)
}

// Notifier pushes realtime events and stores notifications (implemented by notifications).
type Notifier interface {
	Push(userID, eventType string, data any)
	Notify(ctx context.Context, userIDs []string, n notifications.Notice) error
}

// maxBody bounds the length of one message.
const maxBody = 4000

// Service implements conversation logic.
type Service struct {
	convs *mongox.Store[domain.Conversation]
	msgs  *mongox.Store[domain.Message]
	reads *mongox.Store[domain.ConversationRead]
	dir   Directory
	roles RoleChecker
	notif Notifier
}

// NewService creates the messaging service.
func NewService(c *mongox.Client, dir Directory, roles RoleChecker, n Notifier) *Service {
	return &Service{
		convs: mongox.NewStore[domain.Conversation](c.DB, domain.ColConversations),
		msgs:  mongox.NewStore[domain.Message](c.DB, domain.ColMessages),
		reads: mongox.NewStore[domain.ConversationRead](c.DB, domain.ColConvReads),
		dir:   dir, roles: roles, notif: n,
	}
}

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.convs.Col(), mongox.Idx("participantIds", "-lastMessageAt")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.msgs.Col(), mongox.Idx("conversationId", "-createdAt")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.reads.Col(), mongox.Unique("conversationId", "userId"))
}

// pairKey returns the two participants in a stable order.
func pairKey(a, b string) []string {
	if a < b {
		return []string{a, b}
	}
	return []string{b, a}
}

// canWriteTo checks the recipient rule for users without chat.start_any: the
// target must be a teacher, manager or head.
func (s *Service) canWriteTo(ctx context.Context, targetID string) error {
	t, err := s.dir.Get(ctx, targetID)
	if err != nil {
		return err
	}
	ok, err := s.roles.HasRole(ctx, targetID, domain.RoleTeacher, domain.RoleManager, domain.RoleHead)
	if err != nil {
		return err
	}
	if t.Kind != domain.KindStaff || !ok {
		return apperr.Forbidden("you can only write to teachers and managers").WithCode("recipient_not_allowed")
	}
	return nil
}

// Start opens (or reuses) the conversation between the sender and the
// recipient and posts the first message. onBehalfOf is a child ID when a
// guardian writes for a child. unrestricted is true for chat.start_any holders.
func (s *Service) Start(ctx context.Context, senderID, toID, onBehalfOf, body string, unrestricted bool) (*domain.Conversation, *domain.Message, error) {
	if senderID == toID {
		return nil, nil, apperr.Validation("you cannot message yourself")
	}
	if onBehalfOf != "" && !s.dir.IsGuardianOf(ctx, senderID, onBehalfOf) {
		return nil, nil, apperr.Forbidden("you are not the guardian of that student")
	}
	if !unrestricted {
		if err := s.canWriteTo(ctx, toID); err != nil {
			return nil, nil, err
		}
	} else if _, err := s.dir.Get(ctx, toID); err != nil {
		return nil, nil, err
	}
	parts := pairKey(senderID, toID)
	conv, err := s.convs.FindOneOrNil(ctx, bson.M{"participantIds": parts, "onBehalfOf": onBehalfOf})
	if err != nil {
		return nil, nil, err
	}
	if conv == nil {
		conv = &domain.Conversation{ParticipantIDs: parts, OnBehalfOf: onBehalfOf, LastMessageAt: timex.Now()}
		conv.CreatedBy = senderID
		if err := s.convs.Insert(ctx, conv); err != nil {
			return nil, nil, err
		}
	}
	msg, err := s.Send(ctx, conv.ID, senderID, body)
	return conv, msg, err
}

// Send posts a message in a conversation the sender participates in.
func (s *Service) Send(ctx context.Context, convID, senderID, body string) (*domain.Message, error) {
	body = strings.TrimSpace(body)
	if body == "" || len(body) > maxBody {
		return nil, apperr.Validation("message body must be 1 to 4000 characters")
	}
	conv, err := s.participantConv(ctx, convID, senderID)
	if err != nil {
		return nil, err
	}
	m := &domain.Message{ConversationID: convID, SenderID: senderID, OnBehalfOf: conv.OnBehalfOf, Body: body}
	m.CreatedBy = senderID
	if err := s.msgs.Insert(ctx, m); err != nil {
		return nil, err
	}
	preview := body
	if r := []rune(preview); len(r) > 80 {
		preview = string(r[:80])
	}
	if err := s.convs.Update(ctx, convID, bson.M{"lastMessageAt": m.CreatedAt, "lastPreview": preview, "lastSenderId": senderID}); err != nil {
		return nil, err
	}
	s.deliver(ctx, conv, m)
	return m, nil
}

// participantConv loads a conversation and verifies the user participates in it.
func (s *Service) participantConv(ctx context.Context, convID, userID string) (*domain.Conversation, error) {
	conv, err := s.convs.Get(ctx, convID)
	if err != nil {
		return nil, err
	}
	if conv.ParticipantIDs[0] != userID && conv.ParticipantIDs[1] != userID {
		return nil, apperr.Forbidden("you are not part of this conversation")
	}
	return conv, nil
}

// deliver pushes the message to the other participant in realtime and
// stores an in-app notification.
func (s *Service) deliver(ctx context.Context, conv *domain.Conversation, m *domain.Message) {
	other := conv.ParticipantIDs[0]
	if other == m.SenderID {
		other = conv.ParticipantIDs[1]
	}
	s.notif.Push(other, "message", m)
	names, _ := s.dir.DisplayNames(ctx, []string{m.SenderID})
	preview := []rune(m.Body)
	if len(preview) > 80 {
		preview = preview[:80]
	}
	logx.IfErr(s.notif.Notify(ctx, []string{other}, notifications.Notice{Type: "message", Title: "پیام جدید از " + names[m.SenderID],
		Body: string(preview), Data: map[string]any{"conversationId": conv.ID}}), "message notification failed")
}
