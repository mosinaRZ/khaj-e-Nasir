package main

import (
	"context"
	"fmt"
)

// ensureIndexes creates every collection index (idempotent).
func (s *Services) ensureIndexes(ctx context.Context) error {
	steps := []struct {
		name string
		fn   func(context.Context) error
	}{
		{"audit", s.Audit.EnsureIndexes}, {"settings", s.Settings.EnsureIndexes}, {"users", s.Users.EnsureIndexes},
		{"rbac", s.RBAC.EnsureIndexes}, {"auth", s.Auth.EnsureIndexes}, {"notifications", s.Notif.EnsureIndexes},
		{"jobs", s.Jobs.EnsureIndexes}, {"sms", s.SMS.EnsureIndexes}, {"courses", s.Courses.EnsureIndexes},
		{"sessions", s.Sessions.EnsureIndexes}, {"attendance", s.Attendance.EnsureIndexes}, {"scoring", s.Scoring.EnsureIndexes},
		{"grading", s.Grading.EnsureIndexes}, {"exams", s.Exams.EnsureIndexes}, {"live", s.Live.EnsureIndexes},
		{"messaging", s.Messaging.EnsureIndexes}, {"announcements", s.Announce.EnsureIndexes}, {"ads", s.Ads.EnsureIndexes},
		{"finance", s.Finance.EnsureIndexes}, {"payroll", s.Payroll.EnsureIndexes}, {"datasync", s.Sync.EnsureIndexes},
	}
	for _, st := range steps {
		if err := st.fn(ctx); err != nil {
			return fmt.Errorf("indexes for %s: %w", st.name, err)
		}
	}
	return nil
}

// seedDefaults creates default roles, SMS templates, scoring rules and
// settings when they do not exist yet (existing data is never overwritten).
func (s *Services) seedDefaults(ctx context.Context) error {
	if err := s.RBAC.Seed(ctx); err != nil {
		return fmt.Errorf("seed roles: %w", err)
	}
	if err := s.SMS.SeedTemplates(ctx); err != nil {
		return fmt.Errorf("seed sms templates: %w", err)
	}
	if err := s.Scoring.SeedRules(ctx); err != nil {
		return fmt.Errorf("seed scoring rules: %w", err)
	}
	if _, err := s.Settings.App(ctx); err != nil {
		return fmt.Errorf("seed settings: %w", err)
	}
	return nil
}
