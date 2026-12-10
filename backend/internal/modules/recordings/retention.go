package recordings

import (
	"context"
	"log/slog"
	"time"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/modules/notifications"
	"khajenasir-man/internal/pkg/jalali"
	"khajenasir-man/internal/pkg/persian"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/mongox"
)

// runPurge deletes the recording files of a course once the retention time
// (recomputed now, because sessions may have been added) has passed.
func (s *Service) runPurge(ctx context.Context, job domain.ScheduledJob) error {
	courseID, _ := job.Payload["courseId"].(string)
	at, ok := s.purgeTime(ctx, courseID)
	if !ok {
		return nil
	}
	if at.After(timex.Now()) {
		return s.deps.Scheduler.Schedule(ctx, kindPurge, job.Key, at, job.Payload) // course was extended
	}
	list, err := s.recs.Find(ctx, bson.M{"courseId": courseID, "status": bson.M{"$ne": domain.RecPurged}}, mongox.FindOpts{})
	if err != nil {
		return err
	}
	for _, rec := range list {
		if err := s.purgeOne(ctx, &rec); err != nil {
			slog.Error("recordings: purge failed", "recording", rec.ID, "err", err)
			return err
		}
	}
	return nil
}

// purgeOne deletes one recording file and marks the metadata as purged.
func (s *Service) purgeOne(ctx context.Context, rec *domain.Recording) error {
	if rec.FilePath != "" {
		if err := s.deps.Files.Remove(rec.FilePath); err != nil {
			return err
		}
	}
	return s.recs.Update(ctx, rec.ID, bson.M{"status": domain.RecPurged, "purgedAt": timex.Now(), "filePath": ""})
}

// Purge deletes one recording on demand (recordings.purge).
func (s *Service) Purge(ctx context.Context, id string) error {
	rec, err := s.recs.Get(ctx, id)
	if err != nil {
		return err
	}
	return s.purgeOne(ctx, rec)
}

// runNotice warns members two days before the recordings are deleted.
func (s *Service) runNotice(ctx context.Context, job domain.ScheduledJob) error {
	courseID, _ := job.Payload["courseId"].(string)
	at, ok := s.purgeTime(ctx, courseID)
	if !ok || at.Sub(timex.Now()) > noticeLead+timeSlack {
		return nil // the schedule moved; a new notice job was created
	}
	has, err := s.recs.Exists(ctx, bson.M{"courseId": courseID, "status": domain.RecReady})
	if err != nil || !has {
		return err
	}
	course, err := s.deps.Courses.Get(ctx, courseID)
	if err != nil {
		return err
	}
	members, err := s.deps.Courses.MemberIDs(ctx, courseID)
	if err != nil {
		return err
	}
	recipients := append([]string(nil), members...)
	for _, m := range members {
		if gs, err := s.deps.Guardians.GuardiansOf(ctx, m); err == nil {
			recipients = append(recipients, gs...)
		}
	}
	date := persian.Digits(jalali.FromTime(at).String())
	return s.deps.Notifier.Notify(ctx, recipients, notifications.Notice{Type: "recordings.expiring",
		Title: "فایل‌های ضبط‌شده‌ی دوره " + course.Name + " در تاریخ " + date + " حذف می‌شوند",
		Body: "تا قبل از این تاریخ آن‌ها را دانلود کنید.", Data: map[string]any{"courseId": courseID}})
}

// timeSlack tolerates small clock/scheduling differences when validating a notice job.
const timeSlack = 2 * time.Hour
