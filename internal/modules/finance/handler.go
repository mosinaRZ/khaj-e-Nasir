package finance

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes finance endpoints.
type Handler struct {
	svc   *Service
	authz authctx.Authorizer
	audit *audit.Service
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer, a *audit.Service) *Handler {
	return &Handler{svc: svc, authz: authz, audit: a}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "POST", Path: "/v1/finance/fees", Summary: "Define a student's tuition and installments", Tag: "finance", Perm: domain.PermFinanceFees, Handler: h.createFee},
		{Method: "PUT", Path: "/v1/finance/fees/{id}", Summary: "Replace a fee that has no payments", Tag: "finance", Perm: domain.PermFinanceFees, Handler: h.replaceFee},
		{Method: "GET", Path: "/v1/students/{id}/finance", Summary: "A student's fees, installments and payments", Tag: "finance", Perm: domain.PermFinanceViewPay, Target: httpx.PersonFromPath("id"), Handler: h.studentSummary},
		{Method: "POST", Path: "/v1/finance/payments", Summary: "Record a received payment", Tag: "finance", Perm: domain.PermFinanceRecordPay, Handler: h.recordPayment},
		{Method: "GET", Path: "/v1/finance/payments", Summary: "List payments", Tag: "finance", Perm: domain.PermFinanceViewPay, Handler: h.listPayments},
		{Method: "POST", Path: "/v1/finance/payments/{id}/reverse", Summary: "Reverse a payment", Tag: "finance", Perm: domain.PermFinanceReversal, Handler: h.reversePayment},
		{Method: "GET", Path: "/v1/finance/payments/{id}/receipt", Summary: "Printable receipt (HTML)", Tag: "finance", Handler: h.receipt},
		{Method: "POST", Path: "/v1/finance/expenses", Summary: "Record an expense", Tag: "finance", Perm: domain.PermFinanceExpenses, Handler: h.recordExpense},
		{Method: "GET", Path: "/v1/finance/expenses", Summary: "List expenses", Tag: "finance", Perm: domain.PermFinanceDashboard, Handler: h.listExpenses},
		{Method: "POST", Path: "/v1/finance/expenses/{id}/reverse", Summary: "Reverse an expense", Tag: "finance", Perm: domain.PermFinanceReversal, Handler: h.reverseExpense},
		{Method: "GET", Path: "/v1/finance/dashboard", Summary: "Financial dashboard", Tag: "finance", Perm: domain.PermFinanceDashboard, Handler: h.dashboard},
		{Method: "GET", Path: "/v1/finance/overdue", Summary: "Overdue and upcoming installments", Tag: "finance", Perm: domain.PermFinanceDashboard, Handler: h.overdue},
	}
}

// createFee defines a fee.
func (h *Handler) createFee(w http.ResponseWriter, r *http.Request) error {
	var in FeeInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	f, err := h.svc.CreateFee(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "fee.create", "fee", f.ID, nil, f)
	httpx.JSON(w, http.StatusCreated, f)
	return nil
}

// replaceFee replaces a fee that has no payments.
func (h *Handler) replaceFee(w http.ResponseWriter, r *http.Request) error {
	var in FeeInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	f, err := h.svc.ReplaceFee(r.Context(), r.PathValue("id"), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "fee.replace", "fee", f.ID, nil, f)
	httpx.JSON(w, http.StatusOK, f)
	return nil
}

// studentSummary returns the financial overview of a student.
func (h *Handler) studentSummary(w http.ResponseWriter, r *http.Request) error {
	sum, err := h.svc.SummaryFor(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, sum)
	return nil
}

// recordPayment records a received payment and audits it.
func (h *Handler) recordPayment(w http.ResponseWriter, r *http.Request) error {
	var in PaymentInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	p, err := h.svc.RecordPayment(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "payment.record", "payment", p.ID, nil, p)
	httpx.JSON(w, http.StatusCreated, p)
	return nil
}

// listPayments lists payments (?studentId=&from=&to=).
func (h *Handler) listPayments(w http.ResponseWriter, r *http.Request) error {
	from, _ := httpx.QueryTime(r, "from")
	to, _ := httpx.QueryTime(r, "to")
	page, limit := httpx.PageParams(r)
	res, err := h.svc.ListPayments(r.Context(), r.URL.Query().Get("studentId"), from, to, page, limit)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// reversePayment cancels a payment with a reversal record.
func (h *Handler) reversePayment(w http.ResponseWriter, r *http.Request) error {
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
	rev, err := h.svc.ReversePayment(r.Context(), r.PathValue("id"), in.Reason, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "payment.reverse", "payment", r.PathValue("id"), nil, rev)
	httpx.JSON(w, http.StatusCreated, rev)
	return nil
}

// receipt renders a printable receipt for the student, guardians and finance staff.
func (h *Handler) receipt(w http.ResponseWriter, r *http.Request) error {
	p, err := h.svc.GetPayment(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermFinanceViewPay, authctx.Person(p.StudentID)); err != nil {
		return err
	}
	page, err := h.svc.ReceiptHTML(r.Context(), p)
	if err != nil {
		return err
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_, _ = w.Write([]byte(page))
	return nil
}
