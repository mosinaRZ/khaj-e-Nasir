package payroll

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// decide applies the head's approve/reject/edit decision to lines.
func (h *Handler) decide(w http.ResponseWriter, r *http.Request) error {
	var in DecideInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	v, err := h.svc.Decide(r.Context(), r.PathValue("id"), in, uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "payroll.decide", "payroll_run", r.PathValue("id"),
		map[string]any{"action": in.Action, "lines": len(in.LineIDs), "note": in.Note, "newAmount": in.NewAmount})
	httpx.JSON(w, http.StatusOK, v)
	return nil
}

// rejectRun returns the run to draft with a note.
func (h *Handler) rejectRun(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Note string `json:"note"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	run, err := h.svc.RejectRun(r.Context(), r.PathValue("id"), in.Note, uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "payroll.run.reject", "payroll_run", run.ID, map[string]any{"note": in.Note})
	httpx.JSON(w, http.StatusOK, run)
	return nil
}

// approveRun approves the run once all lines are decided.
func (h *Handler) approveRun(w http.ResponseWriter, r *http.Request) error {
	uid, _ := httpx.UserID(r)
	run, err := h.svc.ApproveRun(r.Context(), r.PathValue("id"), uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "payroll.run.approve", "payroll_run", run.ID, nil)
	httpx.JSON(w, http.StatusOK, run)
	return nil
}

// finalize issues payslips and ledger entries for an approved run.
func (h *Handler) finalize(w http.ResponseWriter, r *http.Request) error {
	uid, _ := httpx.UserID(r)
	run, err := h.svc.Finalize(r.Context(), r.PathValue("id"), uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "payroll.run.finalize", "payroll_run", run.ID, map[string]any{"at": now()})
	httpx.JSON(w, http.StatusOK, run)
	return nil
}

// payslips lists a staff member's payslips (self or payroll staff).
func (h *Handler) payslips(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.PayslipsOf(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// canSee checks the caller may view the payslip of the given staff member.
func (h *Handler) canSee(r *http.Request, staffID string) error {
	if err := httpx.Require(r.Context(), h.authz, domain.PermPayslipsView, authctx.Person(staffID)); err != nil {
		return apperr.Forbidden("you may not view this payslip")
	}
	return nil
}

// payslip returns one payslip.
func (h *Handler) payslip(w http.ResponseWriter, r *http.Request) error {
	p, err := h.svc.GetPayslip(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	if err := h.canSee(r, p.StaffID); err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, p)
	return nil
}

// payslipHTML renders a printable payslip.
func (h *Handler) payslipHTML(w http.ResponseWriter, r *http.Request) error {
	p, err := h.svc.GetPayslip(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	if err := h.canSee(r, p.StaffID); err != nil {
		return err
	}
	page, err := h.svc.PayslipHTML(r.Context(), p)
	if err != nil {
		return err
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_, _ = w.Write([]byte(page))
	return nil
}

// markPaid records that a payslip was paid out.
func (h *Handler) markPaid(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Note string `json:"note"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	p, err := h.svc.MarkPaid(r.Context(), r.PathValue("id"), in.Note)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "payroll.payslip.paid", "payslip", p.ID, map[string]any{"note": in.Note})
	httpx.JSON(w, http.StatusOK, p)
	return nil
}
