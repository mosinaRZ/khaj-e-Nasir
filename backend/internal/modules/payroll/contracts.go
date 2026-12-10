package payroll

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// ContractInput defines how a staff member is paid (amounts in rials).
type ContractInput struct {
	StaffID          string         `json:"staffId"`
	Type             string         `json:"type"`
	MonthlyBase      int64          `json:"monthlyBase"`
	HourlyRate       int64          `json:"hourlyRate"`
	PerSessionRate   int64          `json:"perSessionRate"`
	Percents         map[string]int `json:"percents"`
	NotHeldDeduction int64          `json:"notHeldDeduction"`
	ValidFrom        time.Time      `json:"validFrom"`
}

// SaveContract creates a new contract version; the previous active contract
// of the same staff member ends when the new one starts.
func (s *Service) SaveContract(ctx context.Context, in ContractInput, by string) (*domain.StaffContract, error) {
	u, err := s.dir.Get(ctx, in.StaffID)
	if err != nil {
		return nil, err
	}
	if u.Kind != domain.KindStaff {
		return nil, apperr.Validation("contracts are for staff users")
	}
	switch in.Type {
	case domain.ContractMonthly, domain.ContractHourly, domain.ContractPerSession, domain.ContractMixed:
	default:
		return nil, apperr.Validation("type must be monthly, hourly, per_session or mixed")
	}
	if in.MonthlyBase < 0 || in.HourlyRate < 0 || in.PerSessionRate < 0 || in.NotHeldDeduction < 0 {
		return nil, apperr.Validation("amounts cannot be negative")
	}
	percents := domain.DefaultPercents()
	for k, v := range in.Percents {
		if _, known := percents[k]; !known || v < 0 || v > 200 {
			return nil, apperr.Validation("unknown outcome or percent out of range (0-200): " + k)
		}
		percents[k] = v
	}
	from := in.ValidFrom.UTC()
	if in.ValidFrom.IsZero() {
		from = timex.Now()
	}
	c := &domain.StaffContract{StaffID: in.StaffID, Type: in.Type, MonthlyBase: in.MonthlyBase, HourlyRate: in.HourlyRate,
		PerSessionRate: in.PerSessionRate, Percents: percents, NotHeldDeduction: in.NotHeldDeduction, ValidFrom: from, Active: true}
	c.CreatedBy = by
	_, err = s.contracts.Raw(ctx, bson.M{"staffId": in.StaffID, "active": true}, bson.M{"$set": bson.M{"active": false, "validTo": from}}, true)
	if err != nil {
		return nil, err
	}
	if err := s.contracts.Insert(ctx, c); err != nil {
		return nil, err
	}
	return c, nil
}

// ListContracts returns contracts (optionally of one staff member), newest first.
func (s *Service) ListContracts(ctx context.Context, staffID string, activeOnly bool) ([]domain.StaffContract, error) {
	q := bson.M{}
	if staffID != "" {
		q["staffId"] = staffID
	}
	if activeOnly {
		q["active"] = true
	}
	return s.contracts.Find(ctx, q, mongox.FindOpts{Sort: bson.D{{Key: "validFrom", Value: -1}}, Limit: 500})
}

// activeContractsFor returns contracts that overlap the half-open period [from, to).
func (s *Service) activeContractsFor(ctx context.Context, from, to time.Time) ([]domain.StaffContract, error) {
	return s.contracts.Find(ctx, bson.M{"validFrom": bson.M{"$lt": to},
		"$or": []bson.M{{"validTo": nil}, {"validTo": bson.M{"$gt": from}}}}, mongox.FindOpts{})
}
