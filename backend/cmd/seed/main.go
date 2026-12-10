// Command seed performs the one-time installation steps: it creates the
// default roles, creates (or finds) the head account and gives it the head
// role, and optionally imports the official holidays seed file.
//
// Usage:
//
//	go run ./cmd/seed -first علی -last رضایی -national-id 0499370899 -phone 09120000000 \
//	    -holidays ./seed/iran-official-holidays-1405-1406.json
//
// The head account is created as "pending": request an OTP (purpose=activate)
// and call /v1/auth/activate to set the password. With SMS_PROVIDER=log the
// code is printed in the server log.
package main

import (
	"context"
	"encoding/json"
	"flag"
	"fmt"
	"log/slog"
	"os"
	"time"
	_ "time/tzdata"

	"khajenasir-man/internal/config"
	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/rbac"
	"khajenasir-man/internal/modules/settings"
	"khajenasir-man/internal/modules/users"
	"khajenasir-man/internal/pkg/phone"
	"khajenasir-man/internal/platform/events"
	"khajenasir-man/internal/platform/mongox"
)

// main parses flags and runs the seeding steps.
func main() {
	first := flag.String("first", "", "head's first name")
	last := flag.String("last", "", "head's last name")
	nid := flag.String("national-id", "", "head's national ID")
	mobile := flag.String("phone", "", "head's mobile number")
	holidays := flag.String("holidays", "", "path of the holidays seed JSON (optional)")
	flag.Parse()
	log := slog.New(slog.NewTextHandler(os.Stdout, nil))
	if err := run(log, *first, *last, *nid, *mobile, *holidays); err != nil {
		log.Error("seed failed", "err", err)
		os.Exit(1)
	}
}

// run executes the seed steps against the configured database.
func run(log *slog.Logger, first, last, nid, mobile, holidays string) error {
	cfg, err := config.Load()
	if err != nil {
		return err
	}
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Minute)
	defer cancel()
	mc, err := mongox.Connect(ctx, cfg.MongoURI, cfg.MongoDB)
	if err != nil {
		return err
	}
	defer mc.Close(context.Background())

	bus := events.New(log)
	userSvc := users.NewService(mc, bus)
	roleSvc := rbac.NewService(mc)
	setSvc := settings.NewService(mc)
	for _, ensure := range []func(context.Context) error{userSvc.EnsureIndexes, roleSvc.EnsureIndexes, setSvc.EnsureIndexes} {
		if err := ensure(ctx); err != nil {
			return err
		}
	}
	if err := roleSvc.Seed(ctx); err != nil {
		return err
	}
	if first != "" {
		if err := seedHead(ctx, log, userSvc, roleSvc, first, last, nid, mobile); err != nil {
			return err
		}
	}
	if holidays != "" {
		return importHolidays(ctx, log, setSvc, holidays)
	}
	return nil
}

// seedHead creates the head account if needed and assigns the head role.
func seedHead(ctx context.Context, log *slog.Logger, us *users.Service, rs *rbac.Service, first, last, nid, mobile string) error {
	p, err := phone.Normalize(mobile)
	if err != nil {
		return fmt.Errorf("invalid -phone: %w", err)
	}
	u, err := us.ByPhone(ctx, p)
	if err != nil {
		return err
	}
	if u == nil {
		u, err = us.Create(ctx, users.CreateInput{FirstName: first, LastName: last, NationalID: nid, Phone: p, Kind: domain.KindStaff, Title: "رییس"}, "seed")
		if err != nil {
			return err
		}
		log.Info("head user created", "id", u.ID)
	}
	if err := rs.EnsureAssignment(ctx, u.ID, domain.RoleHead, domain.ScopeOrg, "", "seed"); err != nil {
		return err
	}
	log.Info("head role assigned; activate the account with an OTP", "phone", p)
	return nil
}

// importHolidays loads the holidays seed JSON into the database.
func importHolidays(ctx context.Context, log *slog.Logger, ss *settings.Service, path string) error {
	raw, err := os.ReadFile(path)
	if err != nil {
		return err
	}
	var file struct {
		Holidays []struct {
			Date  string `json:"gregorian"`
			Title string `json:"title"`
			Lunar bool   `json:"lunar"`
			Note  string `json:"note"`
		} `json:"holidays"`
	}
	if err := json.Unmarshal(raw, &file); err != nil {
		return err
	}
	list := make([]domain.Holiday, 0, len(file.Holidays))
	for _, h := range file.Holidays {
		list = append(list, domain.Holiday{Date: h.Date, Title: h.Title, Lunar: h.Lunar, Note: h.Note})
	}
	created, updated, err := ss.ImportHolidays(ctx, list, "seed")
	if err != nil {
		return err
	}
	log.Info("holidays imported", "created", created, "updated", updated)
	return nil
}
