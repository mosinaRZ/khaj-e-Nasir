package calendar

import (
	"net/http"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes calendar endpoints.
type Handler struct {
	svc   *Service
	authz authctx.Authorizer
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer) *Handler {
	return &Handler{svc: svc, authz: authz}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/calendar", Summary: "My calendar events (Jalali-ready)", Tag: "calendar", Handler: h.events},
		{Method: "GET", Path: "/v1/calendar/ics", Summary: "My calendar as an iCalendar file", Tag: "calendar", Handler: h.ics},
	}
}

// load resolves the range and builds the events (?from=&to=&student=).
func (h *Handler) load(r *http.Request) ([]Event, error) {
	uid, err := httpx.UserID(r)
	if err != nil {
		return nil, err
	}
	start, _ := timex.CombineTehran(timex.TehranDate(time.Now()), "00:00")
	from, ok := httpx.QueryTime(r, "from")
	if !ok {
		from = start
	}
	to, ok := httpx.QueryTime(r, "to")
	if !ok {
		to = from.AddDate(0, 0, 30)
	}
	financeOK := func(studentID string) bool {
		return httpx.Allowed(r.Context(), h.authz, domain.PermFinanceViewPay, authctx.Person(studentID))
	}
	return h.svc.Build(r.Context(), uid, r.URL.Query().Get("student"), from, to, financeOK)
}

// events returns the calendar events as JSON.
func (h *Handler) events(w http.ResponseWriter, r *http.Request) error {
	list, err := h.load(r)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// ics returns the calendar events as an iCalendar download.
func (h *Handler) ics(w http.ResponseWriter, r *http.Request) error {
	list, err := h.load(r)
	if err != nil {
		return err
	}
	w.Header().Set("Content-Type", "text/calendar; charset=utf-8")
	w.Header().Set("Content-Disposition", `attachment; filename="khajenasir-calendar.ics"`)
	_, _ = w.Write([]byte(ToICS(list, "تقویم خواجه نصیر")))
	return nil
}
