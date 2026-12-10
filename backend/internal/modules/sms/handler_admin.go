package sms

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/phone"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// batches lists bulk batches.
func (h *Handler) batches(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListBatches(r.Context(), r.URL.Query().Get("status"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// approve queues a pending batch.
func (h *Handler) approve(w http.ResponseWriter, r *http.Request) error { return h.decide(w, r, true) }

// reject cancels a pending batch.
func (h *Handler) reject(w http.ResponseWriter, r *http.Request) error { return h.decide(w, r, false) }

// decide applies an approval decision and audits it.
func (h *Handler) decide(w http.ResponseWriter, r *http.Request, approve bool) error {
	uid, _ := httpx.UserID(r)
	b, err := h.svc.DecideBatch(r.Context(), r.PathValue("id"), uid, approve)
	if err != nil {
		return err
	}
	action := "sms.bulk.reject"
	if approve {
		action = "sms.bulk.approve"
	}
	h.audit.RecordMeta(r.Context(), action, "sms_batch", b.ID, map[string]any{"recipients": b.RecipientCount})
	httpx.JSON(w, http.StatusOK, b)
	return nil
}

// outbox returns the delivery log.
func (h *Handler) outbox(w http.ResponseWriter, r *http.Request) error {
	page, limit := httpx.PageParams(r)
	res, err := h.svc.ListOutbox(r.Context(), r.URL.Query().Get("status"), r.URL.Query().Get("to"), page, limit)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// templates lists SMS templates.
func (h *Handler) templates(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListTemplates(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// saveTemplate creates or updates a template by key.
func (h *Handler) saveTemplate(w http.ResponseWriter, r *http.Request) error {
	var in domain.SMSTemplate
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	t, err := h.svc.SaveTemplate(r.Context(), in)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "sms.template.save", "sms_template", t.ID, nil, t)
	httpx.JSON(w, http.StatusOK, t)
	return nil
}

// optout registers a promotional opt-out for a phone number.
func (h *Handler) optout(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Phone string `json:"phone"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	p, err := phone.Normalize(in.Phone)
	if err != nil {
		return apperr.Validation("invalid phone")
	}
	if err := h.svc.OptOut(r.Context(), p); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}
