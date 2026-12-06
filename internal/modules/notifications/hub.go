// Package notifications stores in-app notifications and pushes realtime
// events to connected clients over Server-Sent Events (SSE).
package notifications

import "sync"

// Event is one realtime message pushed to a user.
type Event struct {
	Type string `json:"type"`
	Data any    `json:"data"`
}

// Hub fans events out to the SSE connections of each user.
type Hub struct {
	mu      sync.RWMutex
	clients map[string]map[chan Event]struct{}
}

// NewHub creates an empty hub.
func NewHub() *Hub { return &Hub{clients: map[string]map[chan Event]struct{}{}} }

// Subscribe registers a connection for a user and returns its channel and a
// cancel function that must be called when the connection closes.
func (h *Hub) Subscribe(userID string) (chan Event, func()) {
	ch := make(chan Event, 32)
	h.mu.Lock()
	if h.clients[userID] == nil {
		h.clients[userID] = map[chan Event]struct{}{}
	}
	h.clients[userID][ch] = struct{}{}
	h.mu.Unlock()
	return ch, func() {
		h.mu.Lock()
		delete(h.clients[userID], ch)
		if len(h.clients[userID]) == 0 {
			delete(h.clients, userID)
		}
		h.mu.Unlock()
	}
}

// Publish sends an event to all connections of a user. Slow consumers are
// skipped (the event is dropped for them) so publishers never block.
func (h *Hub) Publish(userID string, e Event) {
	h.mu.RLock()
	defer h.mu.RUnlock()
	for ch := range h.clients[userID] {
		select {
		case ch <- e:
		default:
		}
	}
}
