package sms

import (
	"context"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// Template keys used by other modules.
const (
	TplOTP              = "otp"
	TplAttendanceAbsent = "attendance_absent"
	TplAttendanceLate   = "attendance_late"
	TplSessionSuspended = "session_suspended"
	TplSessionCancelled = "session_cancelled"
	TplExamReminder     = "exam_reminder"
	TplExamRescheduled  = "exam_rescheduled"
	TplExamCancelled    = "exam_cancelled"
)

// promoFooter is appended to every promotional message (opt-out hint).
const promoFooter = "\nلغو ۱۱"

// defaultTemplates are created on first start (editable afterwards).
func defaultTemplates() []domain.SMSTemplate {
	svc := domain.SMSService
	return []domain.SMSTemplate{
		{Key: TplOTP, Category: svc, Body: "کد تایید آموزشگاه خواجه نصیر: {code}", Active: true},
		{Key: TplAttendanceAbsent, Category: svc, Body: "{student} در جلسه {session} دوره {course} ({date}) غایب بود.", Active: true},
		{Key: TplAttendanceLate, Category: svc, Body: "{student} در جلسه {session} دوره {course} ({date}) با {minutes} دقیقه تاخیر حاضر شد.", Active: true},
		{Key: TplSessionSuspended, Category: svc, Body: "جلسه {session} دوره {course} ({date}) تعلیق شد. {reason}", Active: true},
		{Key: TplSessionCancelled, Category: svc, Body: "جلسه {session} دوره {course} ({date}) لغو شد. {reason}", Active: true},
		{Key: TplExamReminder, Category: svc, Body: "یادآوری: آزمون {exam} دوره {course} در تاریخ {date} ساعت {time} برگزار می‌شود.", Active: true},
		{Key: TplExamRescheduled, Category: svc, Body: "زمان آزمون {exam} دوره {course} به {date} ساعت {time} تغییر کرد.", Active: true},
		{Key: TplExamCancelled, Category: svc, Body: "آزمون {exam} دوره {course} لغو شد.", Active: true},
	}
}

// SeedTemplates creates the default templates that do not exist yet.
func (s *Service) SeedTemplates(ctx context.Context) error {
	for _, t := range defaultTemplates() {
		cur, err := s.templates.FindOneOrNil(ctx, bson.M{"key": t.Key})
		if err != nil {
			return err
		}
		if cur == nil {
			if err := s.templates.Insert(ctx, &t); err != nil {
				return err
			}
		}
	}
	return nil
}

// ListTemplates returns all templates.
func (s *Service) ListTemplates(ctx context.Context) ([]domain.SMSTemplate, error) {
	return s.templates.Find(ctx, bson.M{}, mongox.FindOpts{Sort: bson.D{{Key: "key", Value: 1}}})
}

// SaveTemplate creates or updates a template by key.
func (s *Service) SaveTemplate(ctx context.Context, t domain.SMSTemplate) (*domain.SMSTemplate, error) {
	if t.Key == "" || strings.TrimSpace(t.Body) == "" {
		return nil, apperr.Validation("template key and body are required")
	}
	if t.Category != domain.SMSService && t.Category != domain.SMSPromo {
		return nil, apperr.Validation("category must be service or promo")
	}
	cur, err := s.templates.FindOneOrNil(ctx, bson.M{"key": t.Key})
	if err != nil {
		return nil, err
	}
	if cur == nil {
		if err := s.templates.Insert(ctx, &t); err != nil {
			return nil, err
		}
		return &t, nil
	}
	set := bson.M{"body": t.Body, "category": t.Category, "providerTemplateId": t.ProviderTemplateID, "active": t.Active}
	if err := s.templates.Update(ctx, cur.ID, set); err != nil {
		return nil, err
	}
	return s.templates.Get(ctx, cur.ID)
}

// render replaces {placeholders} in a template body with parameter values.
func render(body string, params map[string]string) string {
	pairs := make([]string, 0, len(params)*2)
	for k, v := range params {
		pairs = append(pairs, "{"+k+"}", v)
	}
	return strings.TrimSpace(strings.NewReplacer(pairs...).Replace(body))
}
