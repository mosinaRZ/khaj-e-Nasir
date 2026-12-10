package httpx

import (
	"net"
	"net/http"
	"sync"
	"time"

	"khajenasir-man/internal/platform/authctx"
)

// Limiter is an in-memory token-bucket rate limiter keyed by client.
type Limiter struct {
	mu      sync.Mutex
	rate    float64 // tokens added per second
	burst   float64
	buckets map[string]*bucket
}

// bucket is one client's token bucket state.
type bucket struct {
	tokens float64
	last   time.Time
}

// NewLimiter creates a limiter allowing perMinute requests with a burst size.
func NewLimiter(perMinute, burst int) *Limiter {
	l := &Limiter{rate: float64(perMinute) / 60.0, burst: float64(burst), buckets: map[string]*bucket{}}
	go l.cleanupLoop()
	return l
}

// Allow consumes one token for key and reports whether the request may proceed.
func (l *Limiter) Allow(key string) bool {
	l.mu.Lock()
	defer l.mu.Unlock()
	now := time.Now()
	b, ok := l.buckets[key]
	if !ok {
		b = &bucket{tokens: l.burst, last: now}
		l.buckets[key] = b
	}
	b.tokens += now.Sub(b.last).Seconds() * l.rate
	if b.tokens > l.burst {
		b.tokens = l.burst
	}
	b.last = now
	if b.tokens < 1 {
		return false
	}
	b.tokens--
	return true
}

// cleanupLoop periodically drops idle buckets to bound memory usage.
func (l *Limiter) cleanupLoop() {
	for range time.Tick(5 * time.Minute) {
		l.mu.Lock()
		for k, b := range l.buckets {
			if time.Since(b.last) > 15*time.Minute {
				delete(l.buckets, k)
			}
		}
		l.mu.Unlock()
	}
}

// clientKey identifies the caller for rate limiting (resolved client IP).
func clientKey(r *http.Request) string {
	if ip := authctx.MetaFrom(r.Context()).IP; ip != "" {
		return ip
	}
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		return r.RemoteAddr
	}
	return host
}
