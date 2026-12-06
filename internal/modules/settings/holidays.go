package settings

import (
	"context"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/jalali"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// ListHolidays returns holidays whose Gregorian date is within [from, to]
// (empty bounds are open), ordered by date.
func (s *Service) ListHolidays(ctx context.Context, from, to string) ([]domain.Holiday, error) {
	q := bson.M{}
	r := bson.M{}
	if from != "" {
		r["$gte"] = from
	}
	if to != "" {
		r["$lte"] = to
	}
	if len(r) > 0 {
		q["date"] = r
	}
	return s.holidays.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "date", Value: 1}}})
}

// HolidayOn returns the holiday on a Gregorian "YYYY-MM-DD" date, or nil.
func (s *Service) HolidayOn(ctx context.Context, date string) (*domain.Holiday, error) {
	return s.holidays.FindOneOrNil(ctx, bson.M{"date": date})
}

// normalizeHoliday validates a holiday and fills the Jalali date.
func normalizeHoliday(h *domain.Holiday) error {
	d, err := timex.ParseDate(h.Date)
	if err != nil || h.Title == "" {
		return apperr.Validation("holiday date (YYYY-MM-DD) and title are required")
	}
	h.Jalali = jalali.FromGregorian(d.Year(), int(d.Month()), d.Day()).String()
	return nil
}

// CreateHoliday stores a holiday (one per date).
func (s *Service) CreateHoliday(ctx context.Context, h *domain.Holiday, by string) error {
	if err := normalizeHoliday(h); err != nil {
		return err
	}
	if ok, err := s.holidays.Exists(ctx, bson.M{"date": h.Date}); err != nil {
		return err
	} else if ok {
		return apperr.Conflict("a holiday already exists on this date")
	}
	h.CreatedBy = by
	return s.holidays.Insert(ctx, h)
}

// UpdateHoliday applies a partial update to a holiday.
func (s *Service) UpdateHoliday(ctx context.Context, id string, set bson.M) error {
	if d, ok := set["date"].(string); ok {
		t, err := timex.ParseDate(d)
		if err != nil {
			return apperr.Validation("invalid date")
		}
		set["jalali"] = jalali.FromGregorian(t.Year(), int(t.Month()), t.Day()).String()
	}
	return s.holidays.Update(ctx, id, set)
}

// DeleteHoliday soft-deletes a holiday.
func (s *Service) DeleteHoliday(ctx context.Context, id string) error {
	return s.holidays.SoftDelete(ctx, id)
}

// ImportHolidays upserts holidays by date (used by the seed file import).
// It returns how many were created and how many were updated.
func (s *Service) ImportHolidays(ctx context.Context, list []domain.Holiday, by string) (int, int, error) {
	created, updated := 0, 0
	for i := range list {
		h := list[i]
		if err := normalizeHoliday(&h); err != nil {
			return created, updated, err
		}
		cur, err := s.holidays.FindOneOrNil(ctx, bson.M{"date": h.Date})
		if err != nil {
			return created, updated, err
		}
		if cur == nil {
			h.ID, h.CreatedBy = "", by
			if err := s.holidays.Insert(ctx, &h); err != nil {
				return created, updated, err
			}
			created++
			continue
		}
		set := bson.M{"title": h.Title, "lunar": h.Lunar, "note": h.Note, "jalali": h.Jalali}
		if err := s.holidays.Update(ctx, cur.ID, set); err != nil {
			return created, updated, err
		}
		updated++
	}
	return created, updated, nil
}
