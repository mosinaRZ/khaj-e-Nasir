package recordings

import (
	"net/http"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// Handler exposes recording endpoints.
type Handler struct {
	svc   *Service
	authz authctx.Authorizer
	audit *audit.Service
}

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service, authz authctx.Authorizer, a *audit.Service) *Handler {
	return &Handler{svc: svc, authz: authz, audit: a}
}

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	rec := h.svc.Target("id")
	return []httpx.Route{
		{Method: "GET", Path: "/v1/courses/{id}/recordings", Summary: "List a course's recordings", Tag: "recordings", Perm: domain.PermRecordingsView, Target: httpx.CourseFromPath("id"), Handler: h.list},
		{Method: "GET", Path: "/v1/recordings/{id}/stream", Summary: "Stream a recording (Range supported)", Tag: "recordings", Perm: domain.PermRecordingsView, Target: rec, Handler: h.stream},
		{Method: "GET", Path: "/v1/recordings/{id}/download", Summary: "Download a recording", Tag: "recordings", Perm: domain.PermRecordingsDownload, Target: rec, Handler: h.download},
		{Method: "DELETE", Path: "/v1/recordings/{id}", Summary: "Purge a recording file", Tag: "recordings", Perm: domain.PermRecordingsPurge, Handler: h.purge},
	}
}

// list returns the recordings of a course.
func (h *Handler) list(w http.ResponseWriter, r *http.Request) error {
	list, err := h.svc.ListByCourse(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, map[string]any{"items": list})
	return nil
}

// stream plays a ready recording inline.
func (h *Handler) stream(w http.ResponseWriter, r *http.Request) error {
	return h.serve(w, r, false)
}

// download sends a ready recording as an attachment.
func (h *Handler) download(w http.ResponseWriter, r *http.Request) error {
	return h.serve(w, r, true)
}

// serve streams the recording file with Range support after state checks.
func (h *Handler) serve(w http.ResponseWriter, r *http.Request, attachment bool) error {
	rec, err := h.svc.Get(r.Context(), r.PathValue("id"))
	if err != nil {
		return err
	}
	switch rec.Status {
	case domain.RecPurged:
		return apperr.New(http.StatusGone, "recording_purged", "this recording has been deleted after the retention period")
	case domain.RecReady:
	default:
		return apperr.Conflict("the recording is not ready yet").WithCode("recording_not_ready")
	}
	name := ""
	if attachment {
		name = "recording-" + rec.SessionID + ".mp4"
	}
	return h.svc.deps.Files.Serve(w, r, rec.FilePath, name)
}

// purge deletes a recording file manually.
func (h *Handler) purge(w http.ResponseWriter, r *http.Request) error {
	if err := h.svc.Purge(r.Context(), r.PathValue("id")); err != nil {
		return err
	}
	h.audit.Record(r.Context(), "recording.purge", "recording", r.PathValue("id"), nil, nil)
	httpx.NoContent(w)
	return nil
}
