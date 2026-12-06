package scoring

import (
	"net/http"
	"time"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// listRules returns the automatic scoring rules.
func (h *Handler) listRules(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListRules(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// updateRule changes a rule's points, name or enabled flag.
func (h *Handler) updateRule(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Name    *string `json:"name"`
		Points  *int    `json:"points"`
		Enabled *bool   `json:"enabled"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	rule, err := h.svc.UpdateRule(r.Context(), r.PathValue("key"), in.Name, in.Points, in.Enabled)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "scoring.rule.update", "scoring_rule", rule.ID, nil, rule)
	httpx.JSON(w, http.StatusOK, rule)
	return nil
}

// listEvents returns the score events.
func (h *Handler) listEvents(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListEvents(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// createEvent creates a multiplier event (e.g. double points this week).
func (h *Handler) createEvent(w http.ResponseWriter, r *http.Request) error {
	var in EventInput
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	from, err1 := time.Parse(time.RFC3339, in.From)
	to, err2 := time.Parse(time.RFC3339, in.To)
	if err1 != nil || err2 != nil {
		return apperr.Validation("from and to must be RFC3339 timestamps")
	}
	uid, _ := httpx.UserID(r)
	e, err := h.svc.CreateEvent(r.Context(), in.Name, in.Multiplier, from, to, in.CourseID, in.AppliesTo, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "scoring.event.create", "score_event", e.ID, nil, e)
	httpx.JSON(w, http.StatusCreated, e)
	return nil
}

// updateEvent partially updates a score event.
func (h *Handler) updateEvent(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Name       *string  `json:"name"`
		Multiplier *float64 `json:"multiplier"`
		Active     *bool    `json:"active"`
		AppliesTo  *string  `json:"appliesTo"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	set := map[string]any{}
	httpx.Put(set, "name", in.Name)
	httpx.Put(set, "multiplier", in.Multiplier)
	httpx.Put(set, "active", in.Active)
	httpx.Put(set, "appliesTo", in.AppliesTo)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	if err := h.svc.UpdateEvent(r.Context(), r.PathValue("id"), set); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "scoring.event.update", "score_event", r.PathValue("id"), set)
	httpx.NoContent(w)
	return nil
}

// deleteEvent soft-deletes a score event.
func (h *Handler) deleteEvent(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.DeleteEvent(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}
