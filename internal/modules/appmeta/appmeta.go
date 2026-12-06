// Package appmeta serves the public app configuration and enforces the
// forced-update gate: clients older than the minimum version receive
// 426 Upgrade Required and must update before using the API.
package appmeta

import (
	"context"
	"net/http"
	"strconv"
	"strings"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// SettingsReader gives access to application settings.
type SettingsReader interface {
	App(ctx context.Context) (domain.AppSettings, error)
}

// Service evaluates app versions against the configured gate.
type Service struct {
	settings   SettingsReader
	apiVersion string
}

// NewService creates the appmeta service.
func NewService(st SettingsReader, apiVersion string) *Service {
	return &Service{settings: st, apiVersion: apiVersion}
}

// CompareVersions compares dotted numeric versions ("1.2.10" > "1.2.9").
// It returns -1, 0 or 1; missing parts count as zero.
func CompareVersions(a, b string) int {
	pa, pb := strings.Split(a, "."), strings.Split(b, ".")
	for i := 0; i < len(pa) || i < len(pb); i++ {
		var x, y int
		if i < len(pa) {
			x, _ = strconv.Atoi(strings.TrimSpace(pa[i]))
		}
		if i < len(pb) {
			y, _ = strconv.Atoi(strings.TrimSpace(pb[i]))
		}
		if x != y {
			if x < y {
				return -1
			}
			return 1
		}
	}
	return 0
}

// Gate is middleware that rejects clients below the minimum version of their
// platform. Requests without X-App-Platform/X-App-Version headers pass, as do
// the config, public and webhook routes.
func (s *Service) Gate() httpx.Middleware {
	return func(next http.Handler) http.Handler {
		return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			m := authctx.MetaFrom(r.Context())
			if m.Platform != "" && m.AppVersion != "" && gated(r.URL.Path) {
				if app, err := s.settings.App(r.Context()); err == nil {
					if min := app.MinAppVersion[m.Platform]; min != "" && CompareVersions(m.AppVersion, min) < 0 {
						httpx.WriteError(w, r, apperr.Upgrade("please update the app to continue").WithDetails(map[string]string{
							"minVersion": min, "updateUrl": app.UpdateURL[m.Platform]}))
						return
					}
				}
			}
			next.ServeHTTP(w, r)
		})
	}
}

// gated reports whether the version gate applies to a path.
func gated(path string) bool {
	if !strings.HasPrefix(path, "/v1/") {
		return false
	}
	for _, p := range []string{"/v1/app/config", "/v1/public/", "/v1/live/webhook"} {
		if strings.HasPrefix(path, p) {
			return false
		}
	}
	return true
}

// ConfigResponse is returned by GET /v1/app/config.
type ConfigResponse struct {
	APIVersion      string    `json:"apiVersion"`
	MinVersion      string    `json:"minVersion,omitempty"`
	LatestVersion   string    `json:"latestVersion,omitempty"`
	UpdateURL       string    `json:"updateUrl,omitempty"`
	ForceUpdate     bool      `json:"forceUpdate"`
	UpdateAvailable bool      `json:"updateAvailable"`
	ServerTime      time.Time `json:"serverTime"`
}

// Config evaluates a client's platform/version against the settings.
func (s *Service) Config(ctx context.Context, platform, version string) (*ConfigResponse, error) {
	app, err := s.settings.App(ctx)
	if err != nil {
		return nil, err
	}
	platform = strings.ToLower(platform)
	out := &ConfigResponse{APIVersion: s.apiVersion, MinVersion: app.MinAppVersion[platform], LatestVersion: app.LatestAppVersion[platform],
		UpdateURL: app.UpdateURL[platform], ServerTime: time.Now().UTC()}
	if version != "" {
		out.ForceUpdate = out.MinVersion != "" && CompareVersions(version, out.MinVersion) < 0
		out.UpdateAvailable = out.LatestVersion != "" && CompareVersions(version, out.LatestVersion) < 0
	}
	return out, nil
}

// Handler exposes the public config endpoint.
type Handler struct{ svc *Service }

// NewHandler creates the HTTP handler.
func NewHandler(svc *Service) *Handler { return &Handler{svc: svc} }

// Routes returns the module's routes.
func (h *Handler) Routes() []httpx.Route {
	return []httpx.Route{
		{Method: "GET", Path: "/v1/app/config", Summary: "App version gate and server time", Tag: "app", Public: true, Limit: "public", Handler: h.config},
	}
}

// config returns update information for ?platform=android&version=1.2.0.
func (h *Handler) config(w http.ResponseWriter, r *http.Request) error {
	res, err := h.svc.Config(r.Context(), r.URL.Query().Get("platform"), r.URL.Query().Get("version"))
	if err != nil {
		return err
	}
	httpx.JSON(w, http.StatusOK, res)
	return nil
}
