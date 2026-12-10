package sms

import (
	"context"
	"log/slog"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// SettingsReader gives access to application settings.
type SettingsReader interface {
	App(ctx context.Context) (domain.AppSettings, error)
}

// Directory resolves user IDs to phone numbers.
type Directory interface {
	PhonesFor(ctx context.Context, userIDs []string, includeGuardians bool) ([]string, error)
}

// CourseMembers lists the student IDs of a course.
type CourseMembers interface {
	MemberIDs(ctx context.Context, courseID string) ([]string, error)
}

// Service queues SMS messages and manages templates and batches.
type Service struct {
	client    *mongox.Client
	outbox    *mongox.Store[domain.SMSOutbox]
	templates *mongox.Store[domain.SMSTemplate]
	batches   *mongox.Store[domain.SMSBatch]
	optouts   *mongox.Store[domain.SMSOptOut]
	provider  Provider
	settings  SettingsReader
	dir       Directory
	courses   CourseMembers
	log       *slog.Logger
}

// Request describes one message to enqueue.
type Request struct {
	To          string
	TemplateKey string
	Params      map[string]string
	Body        string // used when TemplateKey is empty
	Category    string // defaults to service
	DedupeKey   string // optional: the same key is never queued twice
}

// NewService creates the SMS service.
func NewService(c *mongox.Client, p Provider, st SettingsReader, dir Directory, log *slog.Logger) *Service {
	return &Service{
		client:    c,
		outbox:    mongox.NewStore[domain.SMSOutbox](c.DB, domain.ColSMSOutbox),
		templates: mongox.NewStore[domain.SMSTemplate](c.DB, domain.ColSMSTemplates),
		batches:   mongox.NewStore[domain.SMSBatch](c.DB, domain.ColSMSBatches),
		optouts:   mongox.NewStore[domain.SMSOptOut](c.DB, domain.ColSMSOptOuts),
		provider:  p, settings: st, dir: dir, log: log,
	}
}

// SetCourseMembers wires the course member lookup (after construction).
func (s *Service) SetCourseMembers(c CourseMembers) { s.courses = c }

// EnsureIndexes creates the collection indexes.
func (s *Service) EnsureIndexes(ctx context.Context) error {
	if err := mongox.EnsureIndexes(ctx, s.outbox.Col(), mongox.UniqueString("dedupeKey"),
		mongox.Idx("status", "nextAttemptAt"), mongox.Idx("batchId"), mongox.Idx("-createdAt")); err != nil {
		return err
	}
	if err := mongox.EnsureIndexes(ctx, s.templates.Col(), mongox.Unique("key")); err != nil {
		return err
	}
	return mongox.EnsureIndexes(ctx, s.optouts.Col(), mongox.Unique("phone"))
}

// build turns a request into an unsaved outbox row (rendering the template).
func (s *Service) build(ctx context.Context, req Request, status string) (*domain.SMSOutbox, error) {
	cat := req.Category
	if cat == "" {
		cat = domain.SMSService
	}
	body := req.Body
	if req.TemplateKey != "" {
		t, err := s.templates.FindOne(ctx, bson.M{"key": req.TemplateKey, "active": true})
		if err != nil {
			return nil, err
		}
		body, cat = render(t.Body, req.Params), t.Category
	}
	if body == "" {
		return nil, apperr.Validation("sms body is empty")
	}
	if cat == domain.SMSPromo {
		body += promoFooter
	}
	return &domain.SMSOutbox{
		To: req.To, Category: cat, TemplateKey: req.TemplateKey, Params: req.Params, Body: body,
		Status: status, NextAttemptAt: timex.Now(), DedupeKey: req.DedupeKey,
	}, nil
}

// Enqueue stores one message for delivery. A duplicate DedupeKey is ignored
// and promotional messages to opted-out numbers are skipped.
func (s *Service) Enqueue(ctx context.Context, req Request) error {
	row, err := s.build(ctx, req, domain.SMSQueued)
	if err != nil {
		return err
	}
	if row.Category == domain.SMSPromo {
		if out, err := s.optouts.Exists(ctx, bson.M{"phone": req.To}); err != nil || out {
			return err
		}
	}
	if err := s.outbox.Insert(ctx, row); err != nil {
		if apperr.Is(err, "duplicate") {
			return nil
		}
		return err
	}
	return nil
}

// EnqueueToUsers sends the same templated message to the phones of users
// (and optionally their guardians); the dedupe key is suffixed per phone.
func (s *Service) EnqueueToUsers(ctx context.Context, userIDs []string, includeGuardians bool, req Request) (int, error) {
	phones, err := s.dir.PhonesFor(ctx, userIDs, includeGuardians)
	if err != nil {
		return 0, err
	}
	n := 0
	for _, p := range phones {
		r := req
		r.To = p
		if req.DedupeKey != "" {
			r.DedupeKey = req.DedupeKey + ":" + p
		}
		if err := s.Enqueue(ctx, r); err != nil {
			return n, err
		}
		n++
	}
	return n, nil
}

// SendOTP delivers a one-time code immediately (not through the retry queue)
// and records the delivery without storing the code itself.
func (s *Service) SendOTP(ctx context.Context, to, code string) error {
	t, err := s.templates.FindOneOrNil(ctx, bson.M{"key": TplOTP})
	if err != nil {
		return err
	}
	var id string
	if t != nil && t.ProviderTemplateID != "" {
		id, err = s.provider.SendPattern(ctx, to, t.ProviderTemplateID, map[string]string{"code": code})
	} else {
		body := "کد تایید: " + code
		if t != nil {
			body = render(t.Body, map[string]string{"code": code})
		}
		id, err = s.provider.SendText(ctx, to, body)
	}
	row := &domain.SMSOutbox{To: to, Category: domain.SMSService, TemplateKey: TplOTP, Body: "[otp]",
		Status: domain.SMSSent, ProviderMessageID: id, NextAttemptAt: timex.Now()}
	if err != nil {
		row.Status, row.Error = domain.SMSFailed, err.Error()
	}
	if ierr := s.outbox.Insert(ctx, row); ierr != nil {
		s.log.Error("sms: otp outbox insert failed", "err", ierr)
	}
	return err
}

// OptOut registers a phone number that declined promotional SMS.
func (s *Service) OptOut(ctx context.Context, phone string) error {
	err := s.optouts.Insert(ctx, &domain.SMSOptOut{Phone: phone})
	if apperr.Is(err, "duplicate") {
		return nil
	}
	return err
}

// ListOutbox returns outbox rows filtered by status and recipient.
func (s *Service) ListOutbox(ctx context.Context, status, to string, page, limit int) (*mongox.Page[domain.SMSOutbox], error) {
	q := bson.M{}
	if status != "" {
		q["status"] = status
	}
	if to != "" {
		q["to"] = to
	}
	return s.outbox.FindPage(ctx, q, bson.D{{Key: "createdAt", Value: -1}}, page, limit)
}
