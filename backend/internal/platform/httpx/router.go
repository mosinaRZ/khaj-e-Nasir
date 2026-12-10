package httpx

import (
	"context"
	"log/slog"
	"net/http"
	"strings"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
)

// HandlerFunc is an HTTP handler that reports failures by returning an error.
type HandlerFunc func(w http.ResponseWriter, r *http.Request) error

// TargetFunc resolves the permission target of a request.
type TargetFunc func(r *http.Request) (authctx.Target, error)

// Verifier authenticates a bearer token.
type Verifier interface {
	Verify(ctx context.Context, token string) (authctx.Principal, error)
}

// Route declares one endpoint together with its authorization rule.
type Route struct {
	Method     string
	Path       string
	Summary    string
	Tag        string
	Perm       string     // permission key required (empty = any authenticated user)
	Target     TargetFunc // permission target (nil = organisation)
	Public     bool       // no authentication required
	QueryToken bool       // also accept ?access_token= (used by SSE streams)
	Limit      string     // optional named rate limiter
	Handler    HandlerFunc
}

// Middleware wraps an http.Handler.
type Middleware func(http.Handler) http.Handler

// Router collects routes and builds the final http.Handler.
type Router struct {
	routes   []Route
	verifier Verifier
	authz    authctx.Authorizer
	mws      []Middleware
	limiters map[string]*Limiter
	log      *slog.Logger
}

// NewRouter creates a router bound to an authenticator and an authorizer.
func NewRouter(v Verifier, a authctx.Authorizer, log *slog.Logger) *Router {
	return &Router{verifier: v, authz: a, log: log, limiters: map[string]*Limiter{}}
}

// Use appends a global middleware (the first added is the outermost).
func (rt *Router) Use(m Middleware) { rt.mws = append(rt.mws, m) }

// SetLimiter registers a named rate limiter usable via Route.Limit.
func (rt *Router) SetLimiter(name string, l *Limiter) { rt.limiters[name] = l }

// Add registers routes.
func (rt *Router) Add(routes ...Route) { rt.routes = append(rt.routes, routes...) }

// Routes returns all registered routes (used for OpenAPI generation).
func (rt *Router) Routes() []Route { return rt.routes }

// Handler builds the http.Handler with all routes and global middleware.
func (rt *Router) Handler() http.Handler {
	mux := http.NewServeMux()
	for _, rte := range rt.routes {
		mux.Handle(rte.Method+" "+rte.Path, rt.wrap(rte))
	}
	var h http.Handler = mux
	for i := len(rt.mws) - 1; i >= 0; i-- {
		h = rt.mws[i](h)
	}
	return h
}

// wrap adds rate limiting, authentication, authorization and error handling to a route.
func (rt *Router) wrap(rte Route) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if l, ok := rt.limiters[rte.Limit]; ok && rte.Limit != "" && !l.Allow(clientKey(r)) {
			WriteError(w, r, apperr.TooMany("too many requests, slow down"))
			return
		}
		if !rte.Public {
			p, err := rt.authenticate(r, rte.QueryToken)
			if err != nil {
				WriteError(w, r, err)
				return
			}
			r = r.WithContext(authctx.WithPrincipal(r.Context(), p))
			if err := rt.authorize(r, rte, p); err != nil {
				WriteError(w, r, err)
				return
			}
		}
		if err := rte.Handler(w, r); err != nil {
			WriteError(w, r, err)
		}
	})
}

// authenticate extracts and verifies the bearer token of a request.
func (rt *Router) authenticate(r *http.Request, allowQuery bool) (authctx.Principal, error) {
	token := ""
	if h := r.Header.Get("Authorization"); strings.HasPrefix(h, "Bearer ") {
		token = strings.TrimSpace(strings.TrimPrefix(h, "Bearer "))
	} else if allowQuery {
		token = r.URL.Query().Get("access_token")
	}
	if token == "" {
		return authctx.Principal{}, apperr.Unauthorized("missing bearer token")
	}
	return rt.verifier.Verify(r.Context(), token)
}

// authorize enforces Route.Perm against the resolved target.
func (rt *Router) authorize(r *http.Request, rte Route, p authctx.Principal) error {
	if rte.Perm == "" {
		return nil
	}
	target := authctx.Org()
	if rte.Target != nil {
		t, err := rte.Target(r)
		if err != nil {
			return err
		}
		target = t
	}
	ok, err := rt.authz.Can(r.Context(), p.UserID, rte.Perm, target)
	if err != nil {
		return err
	}
	if !ok {
		return apperr.Forbidden("missing permission " + rte.Perm)
	}
	return nil
}
