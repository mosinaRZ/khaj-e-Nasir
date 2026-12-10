package settings

import (
	"net/http"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes settings endpoints.
type Handler struct {
	svc   *Service
	audit *audit.Service
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, a *audit.Service) *Handler { return &Handler{svc: svc, audit: a} }

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/rooms", Summary: "List rooms", Tag: "settings", Handler: h.listRooms},
		{Method: "POST", Path: "/v1/rooms", Summary: "Create a room", Tag: "settings", Perm: domain.PermRoomsManage, Handler: h.createRoom},
		{Method: "PATCH", Path: "/v1/rooms/{id}", Summary: "Update a room", Tag: "settings", Perm: domain.PermRoomsManage, Handler: h.updateRoom},
		{Method: "DELETE", Path: "/v1/rooms/{id}", Summary: "Delete a room", Tag: "settings", Perm: domain.PermRoomsManage, Handler: h.deleteRoom},
		{Method: "GET", Path: "/v1/terms", Summary: "List terms", Tag: "settings", Handler: h.listTerms},
		{Method: "POST", Path: "/v1/terms", Summary: "Create a term", Tag: "settings", Perm: domain.PermTermsManage, Handler: h.createTerm},
		{Method: "PATCH", Path: "/v1/terms/{id}", Summary: "Update a term", Tag: "settings", Perm: domain.PermTermsManage, Handler: h.updateTerm},
		{Method: "DELETE", Path: "/v1/terms/{id}", Summary: "Delete a term", Tag: "settings", Perm: domain.PermTermsManage, Handler: h.deleteTerm},
		{Method: "GET", Path: "/v1/holidays", Summary: "List holidays", Tag: "settings", Handler: h.listHolidays},
		{Method: "POST", Path: "/v1/holidays", Summary: "Create a holiday", Tag: "settings", Perm: domain.PermHolidaysManage, Handler: h.createHoliday},
		{Method: "POST", Path: "/v1/holidays/import", Summary: "Import holidays (seed file format)", Tag: "settings", Perm: domain.PermHolidaysManage, Handler: h.importHolidays},
		{Method: "PATCH", Path: "/v1/holidays/{id}", Summary: "Update a holiday", Tag: "settings", Perm: domain.PermHolidaysManage, Handler: h.updateHoliday},
		{Method: "DELETE", Path: "/v1/holidays/{id}", Summary: "Delete a holiday", Tag: "settings", Perm: domain.PermHolidaysManage, Handler: h.deleteHoliday},
		{Method: "GET", Path: "/v1/settings", Summary: "Read application settings", Tag: "settings", Perm: domain.PermSettingsManage, Handler: h.getSettings},
		{Method: "PUT", Path: "/v1/settings", Summary: "Update application settings", Tag: "settings", Perm: domain.PermSettingsManage, Handler: h.putSettings},
	}
}

// listRooms returns all rooms.
func (h *Handler) listRooms(w http.ResponseWriter, r *http.Request) error {
	rooms, err := h.svc.ListRooms(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": rooms})
	return nil
}

// createRoom creates a room.
func (h *Handler) createRoom(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Name     string   `json:"name"`
		Capacity int      `json:"capacity"`
		Features []string `json:"features"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	room := &domain.Room{Name: in.Name, Capacity: in.Capacity, Features: in.Features}
	if err := h.svc.CreateRoom(r.Context(), room, uid); err != nil {
		return err
	}
	httpx.JSON(w, http.StatusCreated, room)
	return nil
}

// updateRoom partially updates a room.
func (h *Handler) updateRoom(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Name     *string   `json:"name"`
		Capacity *int      `json:"capacity"`
		Features *[]string `json:"features"`
		Active   *bool     `json:"active"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	set := map[string]any{}
	httpx.Put(set, "name", in.Name)
	httpx.Put(set, "capacity", in.Capacity)
	httpx.Put(set, "features", in.Features)
	httpx.Put(set, "active", in.Active)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	if err := h.svc.UpdateRoom(r.Context(), r.PathValue("id"), set); err != nil {
		return err
	}
	room, err := h.svc.GetRoom(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, room)
	return nil
}

// deleteRoom soft-deletes a room.
func (h *Handler) deleteRoom(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.DeleteRoom(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// listTerms returns all terms.
func (h *Handler) listTerms(w http.ResponseWriter, r *http.Request) error {
	terms, err := h.svc.ListTerms(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": terms})
	return nil
}

// createTerm creates a term.
func (h *Handler) createTerm(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Name     string    `json:"name"`
		StartsAt time.Time `json:"startsAt"`
		EndsAt   time.Time `json:"endsAt"`
		Current  bool      `json:"current"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	t := &domain.Term{Name: in.Name, StartsAt: in.StartsAt.UTC(), EndsAt: in.EndsAt.UTC(), Current: in.Current}
	if err := h.svc.CreateTerm(r.Context(), t, uid); err != nil {
		return err
	}
	httpx.JSON(w, http.StatusCreated, t)
	return nil
}

// updateTerm partially updates a term.
func (h *Handler) updateTerm(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Name     *string    `json:"name"`
		StartsAt *time.Time `json:"startsAt"`
		EndsAt   *time.Time `json:"endsAt"`
		Current  *bool      `json:"current"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	set := map[string]any{}
	httpx.Put(set, "name", in.Name)
	httpx.Put(set, "startsAt", in.StartsAt)
	httpx.Put(set, "endsAt", in.EndsAt)
	httpx.Put(set, "current", in.Current)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	if err := h.svc.UpdateTerm(r.Context(), r.PathValue("id"), set); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// deleteTerm soft-deletes a term.
func (h *Handler) deleteTerm(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.DeleteTerm(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}
