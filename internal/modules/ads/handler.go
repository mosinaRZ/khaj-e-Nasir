package ads

import (
	"io"
	"net/http"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/storage"
)

// maxPosterBytes is the largest accepted poster image.
const maxPosterBytes = 2 << 20

// posterExt maps sniffed content types to file extensions.
var posterExt = map[string]string{"image/jpeg": ".jpg", "image/png": ".png", "image/webp": ".webp"}

// Handler exposes ad endpoints.
type Handler struct {
	svc   *Service
	audit *audit.Service
	files *storage.Local
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, a *audit.Service, files *storage.Local) *Handler {
	return &Handler{svc: svc, audit: a, files: files}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/public/ads", Summary: "Public home-page posters", Tag: "ads", Public: true, Limit: "public", Handler: h.listPublic},
		{Method: "GET", Path: "/v1/public/ads/{id}/image", Summary: "Public poster image", Tag: "ads", Public: true, Limit: "public", Handler: h.image},
		{Method: "GET", Path: "/v1/ads", Summary: "List all ads (management)", Tag: "ads", Perm: domain.PermAdsManage, Handler: h.listAll},
		{Method: "POST", Path: "/v1/ads", Summary: "Create an ad", Tag: "ads", Perm: domain.PermAdsManage, Handler: h.create},
		{Method: "PATCH", Path: "/v1/ads/{id}", Summary: "Update an ad", Tag: "ads", Perm: domain.PermAdsManage, Handler: h.update},
		{Method: "DELETE", Path: "/v1/ads/{id}", Summary: "Delete an ad", Tag: "ads", Perm: domain.PermAdsManage, Handler: h.delete},
		{Method: "POST", Path: "/v1/ads/{id}/image", Summary: "Upload the poster image", Tag: "ads", Perm: domain.PermAdsManage, Handler: h.upload},
	}
}

// publicView is the public representation of an ad (no internal IDs).
type publicView struct {
	ID           string `json:"id"`
	Title        string `json:"title"`
	Subtitle     string `json:"subtitle,omitempty"`
	ContactPhone string `json:"contactPhone"`
	ImageURL     string `json:"imageUrl,omitempty"`
}

// listPublic returns active posters for the (logged-out) home page.
func (h *Handler) listPublic(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListPublic(r.Context())
	if err != nil {
		return err
	}
	out := make([]publicView, 0, len(list))
	for _, a := range list {
		v := publicView{ID: a.ID, Title: a.Title, Subtitle: a.Subtitle, ContactPhone: a.ContactPhone}
		if a.ImagePath != "" {
			v.ImageURL = "/v1/public/ads/" + a.ID + "/image"
		}
		out = append(out, v)
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": out})
	return nil
}

// image streams a poster image of an active ad.
func (h *Handler) image(w http.ResponseWriter, r *http.Request) error {
	a, err := h.svc.Get(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	if !a.Active || a.ImagePath == "" {
		return apperr.NotFound("poster")
	}
	return h.files.Serve(w, r, a.ImagePath, "")
}

// listAll returns every ad for management.
func (h *Handler) listAll(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListAll(r.Context())
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// create creates an ad.
func (h *Handler) create(w http.ResponseWriter, r *http.Request) error {
	var in Input
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	uid, _ := httpx.UserID(r)
	a, err := h.svc.Create(r.Context(), in, uid)
	if err != nil {
		return err
	}
	h.audit.Record(r.Context(), "ad.create", "ad", a.ID, nil, a)
	httpx.JSON(w, http.StatusCreated, a)
	return nil
}

// update partially updates an ad.
func (h *Handler) update(w http.ResponseWriter, r *http.Request) error {
	var in struct {
		Title        *string `json:"title"`
		Subtitle     *string `json:"subtitle"`
		ContactPhone *string `json:"contactPhone"`
		Active       *bool   `json:"active"`
		Order        *int    `json:"order"`
	}
	if err := httpx.Decode(r, &in); err != nil {
		return err
	}
	set := bson.M{}
	httpx.Put(set, "title", in.Title)
	httpx.Put(set, "subtitle", in.Subtitle)
	httpx.Put(set, "contactPhone", in.ContactPhone)
	httpx.Put(set, "active", in.Active)
	httpx.Put(set, "order", in.Order)
	if err := httpx.RequireChanges(set); err != nil {
		return err
	}
	a, err := h.svc.Update(r.Context(), r.PathValue("id"), set)
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, a)
	return nil
}

// delete removes an ad.
func (h *Handler) delete(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.Delete(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	h.audit.Record(r.Context(), "ad.delete", "ad", r.PathValue("id"), nil, nil)
	httpx.NoContent(w)
	return nil
}

// upload stores the poster image (multipart field "image", max 2 MiB).
func (h *Handler) upload(w http.ResponseWriter, r *http.Request) error {
	id := r.PathValue("id")
	if _, err := h.svc.Get(r.Context(), id); err != nil {
		return err
	}
	r.Body = http.MaxBytesReader(w, r.Body, maxPosterBytes+(64<<10))
	file, _, err := r.FormFile("image")
	if err != nil {
		return apperr.BadRequest("multipart field \"image\" is required")
	}
	defer file.Close()
	head := make([]byte, 512)
	n, _ := io.ReadFull(file, head)
	ext, ok := posterExt[http.DetectContentType(head[:n])]
	if !ok {
		return apperr.Validation("image must be JPEG, PNG or WebP")
	}
	if _, err := file.Seek(0, io.SeekStart); err != nil {
		return err
	}
	rel := "ads/" + id + "/poster" + ext
	if _, err := h.files.Save(rel, file, maxPosterBytes); err != nil {
		return err
	}
	if err := h.svc.SetImage(r.Context(), id, rel); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}
