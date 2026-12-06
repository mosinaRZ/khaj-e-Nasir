package messaging

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/mongox"
)

// ConversationView is a conversation as shown in the inbox.
type ConversationView struct {
	domain.Conversation
	OtherID   string `json:"otherId"`
	OtherName string `json:"otherName"`
	Unread    int64  `json:"unread"`
}

// ListConversations returns the user's conversations, most recent first.
func (s *Service) ListConversations(ctx context.Context, userID string, limit int) ([]ConversationView, error) {
	convs, err := s.convs.Find(ctx, bson.M{"participantIds": userID},
		mongox.FindOpts{Sort: bson.D{{Key: "lastMessageAt", Value: -1}}, Limit: int64(limit)})
	if err != nil {
		return nil, err
	}
	otherIDs := make([]string, 0, len(convs))
	for _, c := range convs {
		otherIDs = append(otherIDs, other(c, userID))
	}
	names, _ := s.dir.DisplayNames(ctx, otherIDs)
	out := make([]ConversationView, 0, len(convs))
	for _, c := range convs {
		o := other(c, userID)
		unread, _ := s.unreadCount(ctx, c.ID, userID)
		out = append(out, ConversationView{Conversation: c, OtherID: o, OtherName: names[o], Unread: unread})
	}
	return out, nil
}

// other returns the participant of a conversation who is not userID.
func other(c domain.Conversation, userID string) string {
	if c.ParticipantIDs[0] == userID {
		return c.ParticipantIDs[1]
	}
	return c.ParticipantIDs[0]
}

// unreadCount counts messages from the other side after the user's read marker.
func (s *Service) unreadCount(ctx context.Context, convID, userID string) (int64, error) {
	q := bson.M{"conversationId": convID, "senderId": bson.M{"$ne": userID}}
	if r, err := s.reads.FindOneOrNil(ctx, bson.M{"conversationId": convID, "userId": userID}); err == nil && r != nil {
		q["createdAt"] = bson.M{"$gt": r.LastReadAt}
	}
	return s.msgs.Count(ctx, q)
}

// Messages returns messages of a conversation the user participates in,
// newest first, optionally only those before a timestamp.
func (s *Service) Messages(ctx context.Context, convID, userID string, before time.Time, limit int) ([]domain.Message, error) {
	if _, err := s.participantConv(ctx, convID, userID); err != nil {
		return nil, err
	}
	return s.messagesOf(ctx, convID, before, limit)
}

// AdminMessages returns messages for moderation (chat.moderate), no participation needed.
func (s *Service) AdminMessages(ctx context.Context, convID string, before time.Time, limit int) ([]domain.Message, error) {
	if _, err := s.convs.Get(ctx, convID); err != nil {
		return nil, err
	}
	return s.messagesOf(ctx, convID, before, limit)
}

// messagesOf loads a page of messages, newest first.
func (s *Service) messagesOf(ctx context.Context, convID string, before time.Time, limit int) ([]domain.Message, error) {
	q := bson.M{"conversationId": convID}
	if !before.IsZero() {
		q["createdAt"] = bson.M{"$lt": before}
	}
	return s.msgs.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}, Limit: int64(limit)})
}

// MarkRead moves the user's read marker of a conversation to now.
func (s *Service) MarkRead(ctx context.Context, convID, userID string) error {
	if _, err := s.participantConv(ctx, convID, userID); err != nil {
		return err
	}
	now := timex.Now()
	cur, err := s.reads.FindOneOrNil(ctx, bson.M{"conversationId": convID, "userId": userID})
	if err != nil {
		return err
	}
	if cur == nil {
		return s.reads.Insert(ctx, &domain.ConversationRead{ConversationID: convID, UserID: userID, LastReadAt: now})
	}
	return s.reads.Update(ctx, cur.ID, bson.M{"lastReadAt": now})
}
