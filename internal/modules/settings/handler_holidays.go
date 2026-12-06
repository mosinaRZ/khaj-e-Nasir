package settings

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/httpx"
)

// listHolidays returns holidays, optionally limited by ?from=&to= (YYYY-MM-DD).
func (h *Handler) listHolidays(w http.ResponseWriter, r *http.Request) error {
	items, err := h.svc.ListHolidays(r.Context(), r.URL.Query().Get("from"), r.URL.Query().Get("to"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": items})
	return nil
}

// createHoliday creates a holiday for one Gregorian date.
func (h *Handler) createHoliday(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Date  string `json:"date"`
		Title string `json:"title"`
		Lunar bool   `json:"lunar"`
		Note  string `json:"note"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	hol := &domain.Holiday{Date: in.Date, Title: in.Title, Lunar: in.Lunar, Note: in.Note}
	if err := h.svc.CreateHoliday(r.Context(), hol, uid); err != nil {
		return err
	}
	h.audit.Record(r.Context(), "holiday.create", "holiday", hol.ID, nil, hol)
	httpx.JSON(w, http.StatusCreated, hol)
	return nil
}

// importHolidays imports the seed file format (see iran-official-holidays-*.json).
func (h *Handler) importHolidays(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Holidays []struct {
			Date  string `json:"gregorian"`
			Title string `json:"title"`
			Lunar bool   `json:"lunar"`
			Note  string `json:"note"`
		} `json:"holidays"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	list := make([]domain.Holiday, 0, len(in.Holidays))
	for _, x := range in.Holidays {
		list = append(list, domain.Holiday{Date: x.Date, Title: x.Title, Lunar: x.Lunar, Note: x.Note})
	}
	uid, _ := httpx.UserID(r)
	created, updated, err := h.svc.ImportHolidays(r.Context(), list, uid)
	if err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "holiday.import", "holiday", "", map[string]any{"created": created, "updated": updated})
	httpx.JSON(w, http.StatusOK, map[string]int{"created": created, "updated": updated})
	return nil
}

// updateHoliday partially updates a holiday.
func (h *Handler) updateHoliday(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Date  *string `json:"date"`
		Title *string `json:"title"`
		Lunar *bool   `json:"lunar"`
		Note  *string `json:"note"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	set := map[string]any{}
	httpx.Put(set, "date", in.Date)
	httpx.Put(set, "title", in.Title)
	httpx.Put(set, "lunar", in.Lunar)
	httpx.Put(set, "note", in.Note)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	if err := h.svc.UpdateHoliday(r.Context(), r.PathValue("id"), set); err != nil {
		return err
	}
	h.audit.RecordMeta(r.Context(), "holiday.update", "holiday", r.PathValue("id"), set)
	httpx.NoContent(w)
	return nil
}

// deleteHoliday soft-deletes a holiday.
func (h *Handler) deleteHoliday(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.DeleteHoliday(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	h.audit.Record(r.Context(), "holiday.delete", "holiday", r.PathValue("id"), nil, nil)
	httpx.NoContent(w)
	return nil
}

// getSettings returns the application settings.
func (h *Handler) getSettings(w http.ResponseWriter, r *http.Request) error {
	s, err := h.svc.App(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, s)
	return nil
}

// putSettings replaces the application settings after validation.
func (h *Handler) putSettings(w http.ResponseWriter, r *http.Request) error {
	var in domain.AppSettings
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	before, _ := h.svc.App(r.Context())
	saved, err := h.svc.SaveApp(r.Context(), in)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "settings.update", "settings", "app", before, saved)
	httpx.JSON(w, http.StatusOK, saved)
	return nil
}
