package datasync

import (
	"net/http"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes sync endpoints.
type Handler struct{ svc *Service }

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service) *Handler { return &Handler{svc: svc} }

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/sync/collections", Summary: "Syncable collections", Tag: "sync", Handler: h.collections},
		{Method: "GET", Path: "/v1/sync/pull", Summary: "Pull changes of a collection after a cursor", Tag: "sync", Handler: h.pull},
		{Method: "POST", Path: "/v1/sync/push", Summary: "Push queued offline writes (idempotent)", Tag: "sync", Handler: h.push},
	}
}

// collections lists the collection names clients can pull.
func (h *Handler) collections(w http.ResponseWriter, r *http.Request) error {
	httpx.JSON(w, http.StatusOK, map[string]any{"items": h.svc.Collections()})
	return nil
}

// pull returns the next batch of changes (?collection=&cursor=&limit=).
func (h *Handler) pull(w http.ResponseWriter, r *http.Request) error {
	p, ok := authctx.PrincipalFrom(r.Context())
	if !ok {
		return apperr.Unauthorized("authentication required")
	}
	q := r.URL.Query()
	pg, err := h.svc.Pull(r.Context(), p, q.Get("collection"), q.Get("cursor"), httpx.QueryInt(r, "limit", 200, 1, 500))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, pg)
	return nil
}

// push applies a batch of queued client writes and reports each result.
func (h *Handler) push(w http.ResponseWriter, r *http.Request) error {
	p, ok := authctx.PrincipalFrom(r.Context())
	if !ok {
		return apperr.Unauthorized("authentication required")
	}
	var in struct {
		Ops []PushOp `json:"ops"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if len(in.Ops) == 0 || len(in.Ops) > 200 {
		return apperr.Validation("ops must contain between 1 and 200 items")
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"results": h.svc.Push(r.Context(), p, in.Ops)})
	return nil
}
