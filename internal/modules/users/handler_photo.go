package users

import (
	"io"
	"net/http"

	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
)

// maxPhotoBytes is the largest accepted profile photo.
const maxPhotoBytes = 2 << 20

// photoExt maps detected content types to file extensions.
var photoExt = map[string]string{"image/jpeg": ".jpg", "image/png": ".png", "image/webp": ".webp"}

// uploadPhoto stores a profile photo (multipart field "photo", max 2 MiB).
func (h *Handler) uploadPhoto(w http.ResponseWriter, r *http.Request) error {
	id := r.PathValue("id")
	if err := h.requireManage(r, id); err != nil {
		return err
	}
	if _, err := h.svc.Get(r.Context(), id); err != nil {
		return err
	}
	r.Body = http.MaxBytesReader(w, r.Body, maxPhotoBytes+(64<<10))
	file, _, err := r.FormFile("photo")
	if err != nil {
		return apperr.BadRequest("multipart field \"photo\" is required")
	}
	defer file.Close()
	head := make([]byte, 512)
	n, _ := io.ReadFull(file, head)
	ext, ok := photoExt[http.DetectContentType(head[:n])]
	if !ok {
		return apperr.Validation("photo must be a JPEG, PNG or WebP image")
	}
	if _, err := file.Seek(0, io.SeekStart); err != nil {
		return err
	}
	rel := "users/" + id + "/photo" + ext
	if _, err := h.files.Save(rel, file, maxPhotoBytes); err != nil {
		return err
	}
	if err := h.svc.SetPhoto(r.Context(), id, rel); err != nil {
		return err
	}
	httpx.NoContent(w)
	return nil
}

// photo streams a profile photo to callers who may view the user.
func (h *Handler) photo(w http.ResponseWriter, r *http.Request) error {
	uid, err := httpx.UserID(r)
	if err != nil {
		return err
	}
	id := r.PathValue("id")
	if !h.canView(r.Context(), uid, id) {
		return apperr.Forbidden("you may not view this user")
	}
	u, err := h.svc.Get(r.Context(), id)
	if err != nil {
		return err
	}
	if u.PhotoPath == "" {
		return apperr.NotFound("photo")
	}
	return h.files.Serve(w, r, u.PhotoPath, "")
}
