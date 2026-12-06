package main

import (
	"log/slog"

	"khajenasir-man/internal/config"
	"khajenasir-man/internal/modules/audit"
	"khajenasir-man/internal/modules/auth"
	"khajenasir-man/internal/modules/jobs"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/modules/rbac"
	"khajenasir-man/internal/modules/scheduling"
	"khajenasir-man/internal/modules/settings"
	"khajenasir-man/internal/modules/sms"
	"khajenasir-man/internal/modules/users"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/livekit"
	"khajenasir-man/internal/platform/mongox"
	"khajenasir-man/internal/platform/storage"
)

// buildCore constructs the foundation services: users, access control,
// authentication, notifications, SMS and the job scheduler.
func buildCore(cfg *config.Config, log *slog.Logger, mc *mongox.Client) *Services {
	s := &Services{Cfg: cfg, Log: log, Mongo: mc, Bus: events.New(log)}
	s.UploadFiles = storage.New(cfg.Storage.UploadsDir)
	s.RecordingFiles = storage.New(cfg.Storage.RecordingsDir)
	s.LK = livekit.New(cfg.LiveKit.URL, cfg.LiveKit.APIURL, cfg.LiveKit.Key, cfg.LiveKit.Secret, cfg.LiveKit.EgressPreset)

	s.Audit = audit.NewService(mc)
	s.Settings = settings.NewService(mc)
	s.Users = users.NewService(mc, s.Bus)
	s.RBAC = rbac.NewService(mc)
	s.RBAC.SetGuardianship(s.Users)
	s.RBAC.Subscribe(s.Bus)
	s.Notif = notifications.NewService(mc, notifications.NewHub())
	s.Jobs = jobs.NewScheduler(mc, log)
	s.SMS = sms.NewService(mc, sms.NewProvider(cfg.SMS, log), s.Settings, s.Users, log)
	s.Auth = auth.NewService(mc, s.Users, s.SMS, s.Settings, s.Audit, auth.Options{
		Secret: cfg.JWTSecret, AccessTTL: cfg.AccessTTL, RefreshTTL: cfg.RefreshTTL,
		ImpersonateTTL: cfg.ImpersonateTTL, OTPTTL: cfg.OTPTTL, OTPMaxAttempts: cfg.OTPMaxAttempts,
	})
	s.Auth.SetHierarchy(s.RBAC)
	s.Auth.Subscribe(s.Bus)
	s.Checker = scheduling.NewChecker(mc)
	return s
}
