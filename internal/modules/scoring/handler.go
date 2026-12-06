package scoring

import (
	"context"
	"net/http"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Members lists the student IDs of a course (implemented by courses).
type Members interface {
	MemberIDs(ctx context.Context, courseID string) ([]string, error)
}

// Subjects returns the person IDs a user acts for (implemented by users).
type Subjects interface {
	Subjects(ctx context.Context, userID string) ([]string, error)
}

// Handler exposes scoring endpoints.
type Handler struct {
	svc      *Service
	authz    authctx.Authorizer
	audit    *audit.Service
	members  Members
	subjects Subjects
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer, a *audit.Service, m Members, sub Subjects) *Handler {
	return &Handler{svc: svc, authz: authz, audit: a, members: m, subjects: sub}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "POST", Path: "/v1/scores", Summary: "Give positive or negative points", Tag: "scoring", Handler: h.give},
		{Method: "POST", Path: "/v1/scores/{id}/reverse", Summary: "Reverse a score entry", Tag: "scoring", Handler: h.reverse},
		{Method: "GET", Path: "/v1/students/{id}/scores", Summary: "A student's points and standing", Tag: "scoring", Perm: domain.PermScoresView, Target: httpx.PersonFromPath("id"), Handler: h.student},
		{Method: "GET", Path: "/v1/leaderboard", Summary: "Institute leaderboard", Tag: "scoring", Perm: domain.PermLeaderboardView, Handler: h.leaderboard},
		{Method: "GET", Path: "/v1/scoring/rules", Summary: "List automatic scoring rules", Tag: "scoring", Perm: domain.PermScoringRulesManage, Handler: h.listRules},
		{Method: "PUT", Path: "/v1/scoring/rules/{key}", Summary: "Update an automatic scoring rule", Tag: "scoring", Perm: domain.PermScoringRulesManage, Handler: h.updateRule},
		{Method: "GET", Path: "/v1/scoring/events", Summary: "List score events", Tag: "scoring", Perm: domain.PermScoringEvents, Handler: h.listEvents},
		{Method: "POST", Path: "/v1/scoring/events", Summary: "Create a multiplier event", Tag: "scoring", Perm: domain.PermScoringEvents, Handler: h.createEvent},
		{Method: "PATCH", Path: "/v1/scoring/events/{id}", Summary: "Update a score event", Tag: "scoring", Perm: domain.PermScoringEvents, Handler: h.updateEvent},
		{Method: "DELETE", Path: "/v1/scoring/events/{id}", Summary: "Delete a score event", Tag: "scoring", Perm: domain.PermScoringEvents, Handler: h.deleteEvent},
	}
}

// give records manual points after a person-scoped permission check.
func (h *Handler) give(w http.ResponseWriter, r *http.Request) error {
	var in GiveInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermScoresGive, authctx.Person(in.StudentID)); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	e, err := h.svc.Give(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "score.give", "score", e.ID, nil, e)
	httpx.JSON(w, http.StatusCreated, e)
	return nil
}

// reverse neutralises a ledger entry after a person-scoped permission check.
func (h *Handler) reverse(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Reason string `json:"reason"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	orig, err := h.svc.Get(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	if err := httpx.Require(r.Context(), h.authz, domain.PermScoresReverse, authctx.Person(orig.StudentID)); err != nil {
		return err
	}
	if in.Reason == "" {
		return apperr.Validation("reason is required")
	}
	uid, _ := httpx.UserID(r)
	rev, err := h.svc.Reverse(r.Context(), orig.ID, in.Reason, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "score.reverse", "score", orig.ID, orig, rev)
	httpx.JSON(w, http.StatusCreated, rev)
	return nil
}

// student returns a student's ledger and standing (all-time and current term).
func (h *Handler) student(w http.ResponseWriter, r *http.Request) error {
	id := r.PathValue("id")
	courseID := r.URL.Query().Get("courseId")
	var members []string
	if courseID != "" {
		members, _ = h.members.MemberIDs(r.Context(), courseID)
	}
	all, err := h.svc.Summarize(r.Context(), id, RangeAll, members)
	if err != nil {
		return err
	}
	term, err := h.svc.Summarize(r.Context(), id, RangeTerm, members)
	if err != nil {
		return err
	}
	items, err := h.svc.ListForStudent(r.Context(), id, courseID, httpx.QueryInt(r, "limit", 100, 1, 500))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"all": all, "term": term, "items": items})
	return nil
}

// leaderboard returns the top students plus the caller's own rows.
func (h *Handler) leaderboard(w http.ResponseWriter, r *http.Request) error {
	rng := RangeAll
	if r.URL.Query().Get("range") == RangeTerm {
		rng = RangeTerm
	}
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	rows, err := h.svc.Leaderboard(r.Context(), rng)
	if err != nil {
		return err
	}
	limit := httpx.QueryInt(r, "limit", 50, 1, 500)
	subjects, _ := h.subjects.Subjects(r.Context(), uid)
	mine := map[string]bool{}
	for _, s := range subjects {
		mine[s] = true
	}
	top := rows
	if len(top) > limit {
		top = top[:limit]
	}
	var me []Row
	for _, row := range rows {
		if mine[row.StudentID] {
			me = append(me, row)
		}
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"range": rng, "items": top, "me": me, "total": len(rows), "generatedAt": time.Now().UTC()})
	return nil
}
