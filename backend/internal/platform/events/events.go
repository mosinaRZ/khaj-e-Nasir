// Package events is a tiny synchronous in-process event bus. Modules publish
// domain events and other modules subscribe, which keeps feature modules
// decoupled (e.g. attendance does not import scoring or sms).
package events

import (
	"context"
	"log/slog"
	"sync"
)

// Handler processes one published payload.
type Handler func(ctx context.Context, payload any) error

// Bus dispatches events to subscribed handlers.
type Bus struct {
	mu   sync.RWMutex
	subs map[string][]Handler
	log  *slog.Logger
}

// New creates an empty bus.
func New(log *slog.Logger) *Bus { return &Bus{subs: map[string][]Handler{}, log: log} }

// Subscribe registers a handler for a topic.
func (b *Bus) Subscribe(topic string, h Handler) {
	b.mu.Lock()
	defer b.mu.Unlock()
	b.subs[topic] = append(b.subs[topic], h)
}

// Publish calls every handler of the topic in registration order. Handler
// errors are logged and never abort the publisher (best-effort side effects).
func (b *Bus) Publish(ctx context.Context, topic string, payload any) {
	b.mu.RLock()
	handlers := append([]Handler(nil), b.subs[topic]...)
	b.mu.RUnlock()
	for _, h := range handlers {
		if err := h(ctx, payload); err != nil {
			b.log.Error("event handler failed", "topic", topic, "err", err)
		}
	}
}
