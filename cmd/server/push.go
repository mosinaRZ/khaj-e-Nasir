package main

import (
	"context"
	"encoding/json"
	"time"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/attendance"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/authctx"
	"khajenasir-man/internal/platform/httpx"
)

// registerPushHandlers registers the writes that clients may queue offline.
// Only attendance recording is supported; finance, user management and live
// classes are intentionally online-only.
func (s *Services) registerPushHandlers() {
	s.Sync.RegisterPush("attendance.record", func(ctx context.Context, p authctx.Principal, payload json.RawMessage) error {
		var in struct {
			SessionID      string                   `json:"sessionId"`
			Entries        []attendance.EntryInput  `json:"entries"`
			ClientTime     time.Time                `json:"clientTime"`
			IdempotencyKey string                   `json:"idempotencyKey"`
		}
		if err := json.Unmarshal(payload, &in); err != nil {
			return apperr.BadRequest("invalid attendance payload")
		}
		if len(in.Entries) == 0 || len(in.Entries) > 300 {
			return apperr.Validation("entries must contain between 1 and 300 items")
		}
		courseID, err := s.Sessions.CourseOf(ctx, in.SessionID)
		if err != nil {
			return err
		}
		target := authctx.Course(courseID)
		if err := httpx.Require(ctx, s.RBAC, domain.PermAttendanceRecord, target); err != nil {
			return err
		}
		canEdit := httpx.Allowed(ctx, s.RBAC, domain.PermAttendanceEdit, target)
		_, changes, err := s.Attendance.Record(ctx, in.SessionID, attendance.RecordInput{
			Entries: in.Entries, ClientTime: in.ClientTime, IdempotencyKey: in.IdempotencyKey}, p.UserID, canEdit)
		if err != nil {
			return err
		}
		for _, c := range changes {
			action := "attendance.create"
			if c.Before != nil {
				action = "attendance.update"
			}
			s.Audit.Record(ctx, action, "attendance", c.After.ID, c.Before, c.After)
		}
		return nil
	})
}
