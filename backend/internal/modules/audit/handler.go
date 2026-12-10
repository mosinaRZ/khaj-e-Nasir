package audit

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes audit log queries over HTTP.
type Handler struct{ svc *Service }

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service) *Handler { return &Handler{svc: svc} }

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/audit", Summary: "Query the audit log", Tag: "audit",
			Perm: domain.PermAuditView, Handler: h.list},
	}
}

// list returns audit entries filtered by actor, entity, action and date range.
func (h *Handler) list(w http.ResponseWriter, r *http.Request) error {
	q := r.URL.Query()
	f := Filter{ActorID: q.Get("actorId"), Entity: q.Get("entity"), EntityID: q.Get("entityId"), Action: q.Get("action")}
	f.From, _ = httpx.QueryTime(r, "from")
	f.To, _ = httpx.QueryTime(r, "to")
	page, limit := httpx.PageParams(r)
	res, err := h.svc.List(r.Context(), f, page, limit)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}
