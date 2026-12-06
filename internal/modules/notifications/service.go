package notifications

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// Notice is the content of a notification to create.
type Notice struct {
	Type  string
	Title string
	Body  string
	Data  map[string]any
}

// Service creates and queries notifications.
type Service struct {
	store *mongox.Store[domain.Notification]
	hub   *Hub
}

// NewService creates the notification service.
func NewService(c *mongox.Client, hub *Hub) *Service {
	return &Service{store: mongox.NewStore[domain.Notification](c.DB, domain.ColNotifications), hub: hub}
}

// Hub returns the realtime hub.
func (s *Service) Hub() *Hub { return s.hub }

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	return mongox.EnsureIndexes(ctx, s.store.Col(), mongox.Idx("userId", "-createdAt"), mongox.Idx("userId", "readAt"))
}

// Notify stores a notification for each user and pushes it in realtime.
func (s *Service) Notify(ctx context.Context, userIDs []string, n Notice) error {
	seen := map[string]bool{}
	for _, id := range userIDs {
		if id == "" || seen[id] {
			continue
		}
		seen[id] = true
		doc := &domain.Notification{UserID: id, Type: n.Type, Title: n.Title, Body: n.Body, Data: n.Data}
		if err := s.store.Insert(ctx, doc); err != nil {
			return err
		}
		s.hub.Publish(id, Event{Type: "notification", Data: doc})
	}
	return nil
}

// Push sends a realtime-only event (not stored), e.g. a new chat message.
func (s *Service) Push(userID, eventType string, data any) {
	s.hub.Publish(userID, Event{Type: eventType, Data: data})
}

// List returns a user's notifications, newest first.
func (s *Service) List(ctx context.Context, userID string, unreadOnly bool, page, limit int) (*mongox.Page[domain.Notification], error) {
	q := bson.M{"userId": userID}
	if unreadOnly {
		q["readAt"] = nil
	}
	return s.store.FindPage(ctx, q, bson.D{{Key: "createdAt", Value: -1}}, page, limit)
}

// UnreadCount returns the number of unread notifications of a user.
func (s *Service) UnreadCount(ctx context.Context, userID string) (int64, error) {
	return s.store.Count(ctx, bson.M{"userId": userID, "readAt": nil})
}

// MarkRead marks one notification of the user as read.
func (s *Service) MarkRead(ctx context.Context, userID, id string) error {
	n, err := s.store.Raw(ctx, bson.M{"_id": id, "userId": userID}, bson.M{"$set": bson.M{"readAt": timex.Now()}}, false)
	if err != nil {
		return err
	}
	if n == 0 {
		return apperr.NotFound("notification")
	}
	return nil
}

// MarkAllRead marks all unread notifications of the user as read.
func (s *Service) MarkAllRead(ctx context.Context, userID string) error {
	_, err := s.store.Raw(ctx, bson.M{"userId": userID, "readAt": nil}, bson.M{"$set": bson.M{"readAt": timex.Now()}}, true)
	return err
}
