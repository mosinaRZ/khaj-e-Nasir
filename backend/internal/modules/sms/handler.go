package sms

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/pkg/phone"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes SMS endpoints.
type Handler struct {
	svc   *Service
	authz authctx.Authorizer
	audit *audit.Service
	dir   Directory
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer, a *audit.Service, dir Directory) *Handler {
	return &Handler{svc: svc, authz: authz, audit: a, dir: dir}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "POST", Path: "/v1/sms/send", Summary: "Send a single SMS", Tag: "sms", Handler: h.sendOne},
		{Method: "POST", Path: "/v1/sms/bulk", Summary: "Create a bulk SMS batch (or dry-run)", Tag: "sms", Handler: h.bulk},
		{Method: "GET", Path: "/v1/sms/batches", Summary: "List bulk batches", Tag: "sms", Perm: domain.PermSMSLogs, Handler: h.batches},
		{Method: "POST", Path: "/v1/sms/batches/{id}/approve", Summary: "Approve a bulk batch", Tag: "sms", Perm: domain.PermSMSBulkApprove, Handler: h.approve},
		{Method: "POST", Path: "/v1/sms/batches/{id}/reject", Summary: "Reject a bulk batch", Tag: "sms", Perm: domain.PermSMSBulkApprove, Handler: h.reject},
		{Method: "GET", Path: "/v1/sms/outbox", Summary: "SMS delivery log", Tag: "sms", Perm: domain.PermSMSLogs, Handler: h.outbox},
		{Method: "GET", Path: "/v1/sms/templates", Summary: "List SMS templates", Tag: "sms", Perm: domain.PermSMSTemplates, Handler: h.templates},
		{Method: "PUT", Path: "/v1/sms/templates", Summary: "Create or update an SMS template", Tag: "sms", Perm: domain.PermSMSTemplates, Handler: h.saveTemplate},
		{Method: "POST", Path: "/v1/sms/optout", Summary: "Register a promo opt-out", Tag: "sms", Perm: domain.PermSMSTemplates, Handler: h.optout},
	}
}

// sendOne sends one SMS to a user (person-scoped check) or to a raw phone (org check).
func (h *Handler) sendOne(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		UserID           string            `json:"userId"`
		Phone            string            `json:"phone"`
		IncludeGuardians bool              `json:"includeGuardians"`
		TemplateKey      string            `json:"templateKey"`
		Params           map[string]string `json:"params"`
		Body             string            `json:"body"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	req := Request{TemplateKey: in.TemplateKey, Params: in.Params, Body: in.Body, Category: domain.SMSService}
	if in.UserID != "" {
		if err := httpx.Require(r.Context(), h.authz, domain.PermSMSSingle, authctx.Person(in.UserID)); err != nil {
			return err
		}
		n, err := h.svc.EnqueueToUsers(r.Context(), []string{in.UserID}, in.IncludeGuardians, req)
		if err != nil {
			return err
		}
		httpx.JSON(w, http.StatusAccepted, map[string]int{"queued": n})
		return nil
	}
	p, err := phone.Normalize(in.Phone)
	if err != nil {
		return apperr.Validation("provide userId or a valid phone")
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermSMSSingle, authctx.Org()); err != nil {
		return err
	}
	req.To = p
	if err := h.svc.Enqueue(r.Context(), req); err != nil {
		return err
	}
	httpx.JSON(w, http.StatusAccepted, map[string]int{"queued": 1})
	return nil
}

// bulk creates a bulk batch after checking permissions per audience member.
func (h *Handler) bulk(w http.ResponseWriter, r *http.Request) error {
	var in BulkInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := h.authorizeBulk(r, in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	res, err := h.svc.CreateBatch(r.Context(), uid, in)
	if err != nil {
		return err
	}
	if res.Batch != nil {
		h.audit.RecordMeta(r.Context(), "sms.bulk.create", "sms_batch", res.Batch.ID,
			map[string]any{"recipients": res.Recipients, "category": in.Category})
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}

// authorizeBulk checks the bulk permission for every course and user in the audience.
func (h *Handler) authorizeBulk(r *http.Request, in BulkInput) error {
	ctx := r.Context()
	if in.Category == domain.SMSPromo {
		return httpx.Require(ctx, h.authz, domain.PermSMSBulkPromo, authctx.Org())
	}
	if len(in.CourseIDs) == 0 && len(in.UserIDs) == 0 {
		return apperr.Validation("provide userIds and/or courseIds")
	}
	for _, c := range in.CourseIDs {
		if err := httpx.Require(ctx, h.authz, domain.PermSMSBulkService, authctx.Course(c)); err != nil {
			return err
		}
	}
	for _, u := range in.UserIDs {
		if err := httpx.Require(ctx, h.authz, domain.PermSMSBulkService, authctx.Person(u)); err != nil {
			return err
		}
	}
	return nil
}
