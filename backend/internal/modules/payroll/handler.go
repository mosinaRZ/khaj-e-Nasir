package payroll

import (
	"net/http"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes payroll endpoints.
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
		{Method: "POST", Path: "/v1/payroll/contracts", Summary: "Create a staff contract version", Tag: "payroll", Perm: domain.PermPayrollContracts, Handler: h.saveContract},
		{Method: "GET", Path: "/v1/payroll/contracts", Summary: "List staff contracts", Tag: "payroll", Perm: domain.PermPayrollContracts, Handler: h.listContracts},
		{Method: "POST", Path: "/v1/payroll/runs", Summary: "Create the payroll draft of a Jalali month", Tag: "payroll", Perm: domain.PermPayrollCompute, Handler: h.createRun},
		{Method: "GET", Path: "/v1/payroll/runs", Summary: "List payroll runs", Tag: "payroll", Handler: h.listRuns},
		{Method: "GET", Path: "/v1/payroll/runs/{id}", Summary: "A run with lines and totals", Tag: "payroll", Handler: h.getRun},
		{Method: "POST", Path: "/v1/payroll/runs/{id}/recompute", Summary: "Refresh the proposals of a draft run", Tag: "payroll", Perm: domain.PermPayrollCompute, Handler: h.recompute},
		{Method: "POST", Path: "/v1/payroll/runs/{id}/submit", Summary: "Submit the draft for review", Tag: "payroll", Perm: domain.PermPayrollCompute, Handler: h.submit},
		{Method: "POST", Path: "/v1/payroll/runs/{id}/lines/{lineId}/comment", Summary: "Review comment on a line", Tag: "payroll", Perm: domain.PermPayrollReview, Handler: h.comment},
		{Method: "POST", Path: "/v1/payroll/runs/{id}/adjustments", Summary: "Add a bonus or deduction", Tag: "payroll", Perm: domain.PermPayrollAdjust, Handler: h.adjust},
		{Method: "POST", Path: "/v1/payroll/runs/{id}/decide", Summary: "Approve, reject or edit lines (head)", Tag: "payroll", Perm: domain.PermPayrollDecide, Handler: h.decide},
		{Method: "POST", Path: "/v1/payroll/runs/{id}/reject", Summary: "Return the run to draft with a note (head)", Tag: "payroll", Perm: domain.PermPayrollDecide, Handler: h.rejectRun},
		{Method: "POST", Path: "/v1/payroll/runs/{id}/approve", Summary: "Approve the whole run (head)", Tag: "payroll", Perm: domain.PermPayrollDecide, Handler: h.approveRun},
		{Method: "POST", Path: "/v1/payroll/runs/{id}/finalize", Summary: "Finalize: issue payslips and ledger entries (head)", Tag: "payroll", Perm: domain.PermPayrollDecide, Handler: h.finalize},
		{Method: "GET", Path: "/v1/staff/{id}/payslips", Summary: "A staff member's payslips", Tag: "payroll", Perm: domain.PermPayslipsView, Target: httpx.PersonFromPath("id"), Handler: h.payslips},
		{Method: "GET", Path: "/v1/payroll/payslips/{id}", Summary: "One payslip", Tag: "payroll", Handler: h.payslip},
		{Method: "GET", Path: "/v1/payroll/payslips/{id}/html", Summary: "Printable payslip (HTML)", Tag: "payroll", Handler: h.payslipHTML},
		{Method: "POST", Path: "/v1/payroll/payslips/{id}/paid", Summary: "Mark a payslip as paid (head)", Tag: "payroll", Perm: domain.PermPayrollDecide, Handler: h.markPaid},
	}
}

// requireViewer lets payroll staff (compute, review or decide) read runs.
func (h *Handler) requireViewer(r *http.Request) error {
	return httpx.RequireAny(r.Context(), h.authz,
		[]string{domain.PermPayrollCompute, domain.PermPayrollReview, domain.PermPayrollDecide}, authctx.Org())
}

// saveContract creates a new contract version.
func (h *Handler) saveContract(w http.ResponseWriter, r *http.Request) error {
	var in ContractInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	c, err := h.svc.SaveContract(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "payroll.contract.save", "staff_contract", c.ID, nil, c)
	httpx.JSON(w, http.StatusCreated, c)
	return nil
}

// listContracts lists contracts (?staffId=&active=true).
func (h *Handler) listContracts(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListContracts(r.Context(), r.URL.Query().Get("staffId"), r.URL.Query().Get("active") == "true")
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// createRun creates the draft run of a Jalali month.
func (h *Handler) createRun(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Year  int `json:"year"`
		Month int `json:"month"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	v, err := h.svc.CreateRun(r.Context(), in.Year, in.Month, uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "payroll.run.create", "payroll_run", v.Run.ID, map[string]any{"year": in.Year, "month": in.Month})
	httpx.JSON(w, http.StatusCreated, v)
	return nil
}

// listRuns lists payroll runs.
func (h *Handler) listRuns(w http.ResponseWriter, r *http.Request) error {
	if err := h.requireViewer(r); err != nil {
		return err
	}
	list, err := h.svc.ListRuns(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// getRun returns a run with lines and totals.
func (h *Handler) getRun(w http.ResponseWriter, r *http.Request) error {
	if err := h.requireViewer(r); err != nil {
		return err
	}
	v, err := h.svc.View(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, v)
	return nil
}

// recompute refreshes the proposals of a draft run.
func (h *Handler) recompute(w http.ResponseWriter, r *http.Request) error {
	v, err := h.svc.Recompute(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, v)
	return nil
}

// submit moves the draft to review.
func (h *Handler) submit(w http.ResponseWriter, r *http.Request) error {
	run, err := h.svc.Submit(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, run)
	return nil
}

// comment stores a reviewer's remark on a line.
func (h *Handler) comment(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Comment string `json:"comment"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := h.svc.Comment(r.Context(), r.PathValue("id"), r.PathValue("lineId"), in.Comment); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// adjust adds a manual bonus or deduction line.
func (h *Handler) adjust(w http.ResponseWriter, r *http.Request) error {
	var in AdjustInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	l, err := h.svc.AddAdjustment(r.Context(), r.PathValue("id"), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "payroll.adjustment", "payroll_run", r.PathValue("id"), nil, l)
	httpx.JSON(w, http.StatusCreated, l)
	return nil
}

// now returns the current UTC time (kept as a function for readability in handlers).
func now() time.Time { return time.Now().UTC() }
