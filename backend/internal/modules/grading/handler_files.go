package grading

import (
	"io"
	"net/http"
	"strconv"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/httpx"
	"khajenasir-man/internal/platform/logx"
	"khajenasir-man/internal/platform/storage"
)

// maxAttachmentBytes is the largest accepted assignment attachment.
const maxAttachmentBytes = 5 << 20

// allowedAttachmentTypes lists sniffed content types accepted as attachments.
var allowedAttachmentTypes = map[string]bool{
	"application/pdf": true, "image/png": true, "image/jpeg": true, "image/webp": true,
}

// uploadAttachment stores a PDF or image (multipart field "file", max 5 MiB).
func (h *Handler) uploadAttachment(w http.ResponseWriter, r *http.Request) error {
	id := r.PathValue("id")
	r.Body = http.MaxBytesReader(w, r.Body, maxAttachmentBytes+(64<<10))
	file, hdr, err := r.FormFile("file")
	if err != nil {
		return apperr.BadRequest("multipart field \"file\" is required")
	}
	defer file.Close()
	head := make([]byte, 512)
	n, _ := io.ReadFull(file, head)
	if !allowedAttachmentTypes[http.DetectContentType(head[:n])] {
		return apperr.Validation("only PDF, PNG, JPEG and WebP files are allowed")
	}
	if _, err := file.Seek(0, io.SeekStart); err != nil {
		return err
	}
	name := storage.SafeName(hdr.Filename)
	rel := "assignments/" + id + "/" + strconv.FormatInt(int64(len(name)), 10) + "-" + name
	size, err := h.files.Save(rel, file, maxAttachmentBytes)
	if err != nil {
		return err
	}
	if err := h.svc.AddAttachment(r.Context(), id, domain.Attachment{Name: name, Path: rel, Size: size}); err != nil {
		logx.IfErr(h.files.Remove(rel), "could not remove an uploaded file")
		return err
	}
	httpx.NoContent(w)
	return nil
}

// downloadAttachment streams an attachment to course members and staff.
func (h *Handler) downloadAttachment(w http.ResponseWriter, r *http.Request) error {
	a, err := h.svc.GetAssignment(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	idx, err := strconv.Atoi(r.PathValue("index"))
	if err != nil || idx < 0 || idx >= len(a.Attachments) {
		return apperr.NotFound("attachment")
	}
	att := a.Attachments[idx]
	return h.files.Serve(w, r, att.Path, att.Name)
}
