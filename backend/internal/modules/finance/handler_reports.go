package finance

import (
	"net/http"
	"time"

	"khajenasir-man/internal/pkg/jalali"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// recordExpense records an expense and audits it.
func (h *Handler) recordExpense(w http.ResponseWriter, r *http.Request) error {
	var in ExpenseInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	e, err := h.svc.RecordExpense(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "expense.record", "expense", e.ID, nil, e)
	httpx.JSON(w, http.StatusCreated, e)
	return nil
}

// listExpenses lists expenses (?category=&from=&to=).
func (h *Handler) listExpenses(w http.ResponseWriter, r *http.Request) error {
	from, _ := httpx.QueryTime(r, "from")
	to, _ := httpx.QueryTime(r, "to")
	page, limit := httpx.PageParams(r)
	res, err := h.svc.ListExpenses(r.Context(), r.URL.Query().Get("category"), from, to, page, limit)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// reverseExpense cancels an expense with a reversal record.
func (h *Handler) reverseExpense(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Reason string `json:"reason"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if in.Reason == "" {
		return apperr.Validation("reason is required")
	}
	uid, _ := httpx.UserID(r)
	rev, err := h.svc.ReverseExpense(r.Context(), r.PathValue("id"), in.Reason, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "expense.reverse", "expense", r.PathValue("id"), nil, rev)
	httpx.JSON(w, http.StatusCreated, rev)
	return nil
}

// dashboard returns the financial overview. Range: ?from=&to= (RFC3339/date),
// or ?jy=1405&jm=9 for one Jalali month, default: the last 12 Jalali months.
func (h *Handler) dashboard(w http.ResponseWriter, r *http.Request) error {
	from, to, err := dashboardRange(r)
	if err != nil {
		return err
	}
	d, err := h.svc.BuildDashboard(r.Context(), from, to)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, d)
	return nil
}

// dashboardRange resolves the requested dashboard time range.
func dashboardRange(r *http.Request) (time.Time, time.Time, error) {
	if jy, jm := httpx.QueryInt(r, "jy", 0, 0, 3000), httpx.QueryInt(r, "jm", 0, 0, 12); jy > 0 && jm > 0 {
		from, to := jalali.MonthRange(jy, jm)
		return from, to, nil
	}
	from, hasFrom := httpx.QueryTime(r, "from")
	to, hasTo := httpx.QueryTime(r, "to")
	if hasFrom && hasTo {
		if !to.After(from) {
			return from, to, apperr.Validation("to must be after from")
		}
		return from, to, nil
	}
	now := jalali.FromTime(time.Now())
	start := jalali.Date{Year: now.Year - 1, Month: now.Month, Day: 1}
	from, _ = jalali.MonthRange(start.Year, start.Month)
	_, to = jalali.MonthRange(now.Year, now.Month)
	return from, to, nil
}

// overdue lists overdue installments (?upcomingDays=N also includes those due soon).
func (h *Handler) overdue(w http.ResponseWriter, r *http.Request) error {
	items, err := h.svc.Overdue(r.Context(), httpx.QueryInt(r, "upcomingDays", 0, 0, 365))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": items})
	return nil
}
