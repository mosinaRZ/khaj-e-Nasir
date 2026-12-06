package main

import (
	"context"
	"net/http"
	"time"

	"khajenasir-man/internal/modules/ads"
	"khajenasir-man/internal/modules/announcements"
	"khajenasir-man/internal/modules/appmeta"
	"khajenasir-man/internal/modules/attendance"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/modules/auth"
	"khajenasir-man/internal/modules/calendar"
	"khajenasir-man/internal/modules/courses"
	"khajenasir-man/internal/modules/datasync"
	"khajenasir-man/internal/modules/exams"
	"khajenasir-man/internal/modules/finance"
	"khajenasir-man/internal/modules/grading"
	"khajenasir-man/internal/modules/live"
	"khajenasir-man/internal/modules/messaging"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/overview"
	"khajenasir-man/internal/modules/payroll"
	"khajenasir-man/internal/modules/rbac"
	"khajenasir-man/internal/modules/recordings"
	"khajenasir-man/internal/modules/reports"
	"khajenasir-man/internal/modules/scoring"
	"khajenasir-man/internal/modules/security"
	"khajenasir-man/internal/modules/sessions"
	"khajenasir-man/internal/modules/settings"
	"khajenasir-man/internal/modules/sms"
	"khajenasir-man/internal/modules/users"
	"khajenasir-man/internal/platform/httpx"
)

// buildRouter creates the HTTP router: global middleware, rate limiters and
// the routes of every module.
func (s *Services) buildRouter() *httpx.Router {
	rt := httpx.NewRouter(s.Auth, s.RBAC, s.Log)
	rt.Use(httpx.ClientMeta(s.Cfg.TrustProxy))
	rt.Use(httpx.Recover(s.Log))
	rt.Use(httpx.AccessLog(s.Log))
	rt.Use(httpx.SecureHeaders())
	rt.Use(httpx.CORS(s.Cfg.CORSOrigins))
	rt.Use(s.AppMeta.Gate())
	rt.SetLimiter("auth", httpx.NewLimiter(30, 15))
	rt.SetLimiter("public", httpx.NewLimiter(120, 60))

	rt.Add(s.coreRoutes()...)
	rt.Add(s.academicRoutes()...)
	rt.Add(s.opsRoutes()...)
	rt.Add(s.systemRoutes(rt)...)
	return rt
}

// coreRoutes returns routes of users, access control, auth and communication basics.
func (s *Services) coreRoutes() []httpx.Route {
	authz := s.RBAC
	var out []httpx.Route
	out = append(out, auth.NewHandler(s.Auth).Routes()...)
	out = append(out, users.NewHandler(s.Users, authz, s.RBAC, s.Audit, s.UploadFiles).Routes()...)
	out = append(out, rbac.NewHandler(s.RBAC, s.Audit).Routes()...)
	out = append(out, audit.NewHandler(s.Audit).Routes()...)
	out = append(out, settings.NewHandler(s.Settings, s.Audit).Routes()...)
	out = append(out, notifications.NewHandler(s.Notif).Routes()...)
	out = append(out, sms.NewHandler(s.SMS, authz, s.Audit, s.Users).Routes()...)
	return out
}

// academicRoutes returns routes of courses, sessions, attendance, scoring, grading and exams.
func (s *Services) academicRoutes() []httpx.Route {
	authz := s.RBAC
	sessionTarget := s.Sessions.TargetFromPath("id")
	var out []httpx.Route
	out = append(out, courses.NewHandler(s.Courses, authz, s.Audit).Routes()...)
	out = append(out, sessions.NewHandler(s.Sessions, authz, s.Audit).Routes()...)
	out = append(out, attendance.NewHandler(s.Attendance, authz, s.Audit, sessionTarget).Routes()...)
	out = append(out, scoring.NewHandler(s.Scoring, authz, s.Audit, s.Courses, s.Users).Routes()...)
	out = append(out, grading.NewHandler(s.Grading, authz, s.Audit, s.UploadFiles, s.Users).Routes()...)
	out = append(out, exams.NewHandler(s.Exams, authz, s.Audit).Routes()...)
	return out
}

// opsRoutes returns routes of live classes, recordings, communication, finance and reporting.
func (s *Services) opsRoutes() []httpx.Route {
	authz := s.RBAC
	sessionTarget := s.Sessions.TargetFromPath("id")
	var out []httpx.Route
	out = append(out, live.NewHandler(s.Live, s.LK, authz, s.Audit, sessionTarget).Routes()...)
	out = append(out, recordings.NewHandler(s.Recordings, authz, s.Audit).Routes()...)
	out = append(out, messaging.NewHandler(s.Messaging, authz).Routes()...)
	out = append(out, announcements.NewHandler(s.Announce, authz, s.Audit).Routes()...)
	out = append(out, ads.NewHandler(s.Ads, s.Audit, s.UploadFiles).Routes()...)
	out = append(out, finance.NewHandler(s.Finance, authz, s.Audit).Routes()...)
	out = append(out, payroll.NewHandler(s.Payroll, authz, s.Audit).Routes()...)
	out = append(out, reports.NewHandler(s.Reports, authz).Routes()...)
	out = append(out, security.NewHandler(s.Security, s.Audit).Routes()...)
	out = append(out, appmeta.NewHandler(s.AppMeta).Routes()...)
	out = append(out, datasync.NewHandler(s.Sync).Routes()...)
	out = append(out, calendar.NewHandler(s.Calendar, authz).Routes()...)
	out = append(out, overview.NewHandler(s.Overview).Routes()...)
	return out
}

// systemRoutes returns health checks and (optionally) the generated OpenAPI document.
func (s *Services) systemRoutes(rt *httpx.Router) []httpx.Route {
	routes := []httpx.Route{
		{Method: "GET", Path: "/healthz", Summary: "Liveness probe", Tag: "system", Public: true, Handler: func(w http.ResponseWriter, r *http.Request) error {
			httpx.JSON(w, http.StatusOK, map[string]string{"status": "ok"})
			return nil
		}},
		{Method: "GET", Path: "/readyz", Summary: "Readiness probe (database reachable)", Tag: "system", Public: true, Handler: func(w http.ResponseWriter, r *http.Request) error {
			ctx, cancel := context.WithTimeout(r.Context(), 3*time.Second)
			defer cancel()
			if err := s.Mongo.Ping(ctx); err != nil {
				httpx.JSON(w, http.StatusServiceUnavailable, map[string]string{"status": "database unavailable"})
				return nil
			}
			httpx.JSON(w, http.StatusOK, map[string]string{"status": "ready"})
			return nil
		}},
	}
	if s.Cfg.ExposeDocs {
		routes = append(routes, httpx.Route{Method: "GET", Path: "/v1/openapi.json", Summary: "Generated OpenAPI document", Tag: "system", Public: true,
			Handler: func(w http.ResponseWriter, r *http.Request) error {
				httpx.JSON(w, http.StatusOK, httpx.BuildOpenAPI(rt.Routes(), "Khajenasir Man API", s.Cfg.AppVersionLabel))
				return nil
			}})
	}
	return routes
}
