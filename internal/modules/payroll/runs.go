package payroll

import (
	"context"
	"sort"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/jalali"
	"khajenasir-man/internal/platform/apperr"
	"khajenasir-man/internal/platform/mongox"
)

// StaffTotal is the effective total of one staff member in a run.
type StaffTotal struct {
	StaffID    string `json:"staffId"`
	Name       string `json:"name"`
	Gross      int64  `json:"gross"`
	Deductions int64  `json:"deductions"`
	Net        int64  `json:"net"`
	Pending    int    `json:"pendingLines"`
	NeedReview int    `json:"needsReviewLines"`
}

// RunView is a run with its lines and per-staff totals.
type RunView struct {
	Run   domain.PayrollRun    `json:"run"`
	Lines []domain.PayrollLine `json:"lines"`
	Staff []StaffTotal         `json:"staff"`
}

// CreateRun creates the draft run of a Jalali month and computes proposals.
func (s *Service) CreateRun(ctx context.Context, year, month int, by string) (*RunView, error) {
	if month < 1 || month > 12 || year < 1380 || year > 1500 {
		return nil, apperr.Validation("year (1380-1500) and month (1-12) must be Jalali values")
	}
	run := &domain.PayrollRun{Year: year, Month: month, Status: domain.RunDraft}
	run.CreatedBy = by
	if err := s.runs.Insert(ctx, run); err != nil {
		if apperr.Is(err, "duplicate") {
			return nil, apperr.Conflict("a payroll run already exists for this month").WithCode("run_exists")
		}
		return nil, err
	}
	if err := s.generate(ctx, run); err != nil {
		return nil, err
	}
	return s.View(ctx, run.ID)
}

// isGenerated reports whether a line was produced by the compute step (not manual).
func isGenerated(l domain.PayrollLine) bool {
	return l.Kind == domain.LineBase || l.Kind == domain.LineSession || (l.Kind == domain.LineDeduction && l.SessionID != "")
}

// generate computes the proposal lines of every contract for the run's month.
func (s *Service) generate(ctx context.Context, run *domain.PayrollRun) error {
	from, to := jalali.MonthRange(run.Year, run.Month)
	contracts, err := s.activeContractsFor(ctx, from, to)
	if err != nil {
		return err
	}
	for _, c := range contracts {
		sess, err := s.sessions.Find(ctx, bson.M{"teacherId": c.StaffID, "startsAt": bson.M{"$gte": from, "$lt": to}}, mongox.FindOpts{Sort: bson.D{{Key: "startsAt", Value: 1}}})
		if err != nil {
			return err
		}
		originals, err := s.originalsOf(ctx, sess)
		if err != nil {
			return err
		}
		for _, l := range ComputeLines(c, sess, originals) {
			l.RunID = run.ID
			l.CreatedBy = "system"
			if err := s.lines.Insert(ctx, &l); err != nil {
				return err
			}
		}
	}
	return nil
}

// originalsOf loads the sessions that the makeups in sess replace.
func (s *Service) originalsOf(ctx context.Context, sess []domain.Session) (map[string]domain.Session, error) {
	ids := []string{}
	for _, x := range sess {
		if x.IsMakeup && x.MakeupOf != "" {
			ids = append(ids, x.MakeupOf)
		}
	}
	list, err := s.sessions.GetMany(ctx, ids)
	if err != nil {
		return nil, err
	}
	m := make(map[string]domain.Session, len(list))
	for _, x := range list {
		m[x.ID] = x
	}
	return m, nil
}

// Recompute refreshes the system proposals of a draft run (manual lines and
// decisions on manual lines are kept; proposals are regenerated as pending).
func (s *Service) Recompute(ctx context.Context, runID string) (*RunView, error) {
	run, err := s.mustOpen(ctx, runID, domain.RunDraft)
	if err != nil {
		return nil, err
	}
	old, err := s.lines.Find(ctx, bson.M{"runId": runID}, mongox.FindOpts{})
	if err != nil {
		return nil, err
	}
	for _, l := range old {
		if isGenerated(l) || l.AdjustsLineID != "" {
			if err := s.lines.SoftDelete(ctx, l.ID); err != nil {
				return nil, err
			}
		}
	}
	if err := s.generate(ctx, run); err != nil {
		return nil, err
	}
	return s.View(ctx, runID)
}

// mustOpen loads a run and requires it to be in one of the given statuses.
func (s *Service) mustOpen(ctx context.Context, runID string, statuses ...string) (*domain.PayrollRun, error) {
	run, err := s.runs.Get(ctx, runID)
	if err != nil {
		return nil, err
	}
	for _, st := range statuses {
		if run.Status == st {
			return run, nil
		}
	}
	return nil, apperr.Conflict("the payroll run is " + run.Status).WithCode("invalid_run_state")
}

// ListRuns returns all runs, newest month first.
func (s *Service) ListRuns(ctx context.Context) ([]domain.PayrollRun, error) {
	return s.runs.Find(ctx, bson.M{}, mongox.FindOpts{Sort: bson.D{{Key: "year", Value: -1}, {Key: "month", Value: -1}}, Limit: 120})
}

// View returns a run with its lines and per-staff totals.
func (s *Service) View(ctx context.Context, runID string) (*RunView, error) {
	run, err := s.runs.Get(ctx, runID)
	if err != nil {
		return nil, err
	}
	lines, err := s.lines.Find(ctx, bson.M{"runId": runID}, mongox.FindOpts{Sort: bson.D{{Key: "staffId", Value: 1}, {Key: "createdAt", Value: 1}}})
	if err != nil {
		return nil, err
	}
	return &RunView{Run: *run, Lines: lines, Staff: s.totalsByStaff(ctx, lines)}, nil
}

// totalsByStaff groups lines per staff member and sums their effective amounts.
func (s *Service) totalsByStaff(ctx context.Context, lines []domain.PayrollLine) []StaffTotal {
	groups := map[string][]domain.PayrollLine{}
	order := []string{}
	for _, l := range lines {
		if _, ok := groups[l.StaffID]; !ok {
			order = append(order, l.StaffID)
		}
		groups[l.StaffID] = append(groups[l.StaffID], l)
	}
	names, _ := s.dir.DisplayNames(ctx, order)
	out := make([]StaffTotal, 0, len(order))
	for _, id := range order {
		g, d := Totals(groups[id])
		t := StaffTotal{StaffID: id, Name: names[id], Gross: g, Deductions: d, Net: g - d}
		for _, l := range groups[id] {
			if l.Decision == domain.DecPending {
				t.Pending++
			}
			if l.NeedsReview {
				t.NeedReview++
			}
		}
		out = append(out, t)
	}
	sort.Slice(out, func(i, j int) bool { return out[i].Name < out[j].Name })
	return out
}
