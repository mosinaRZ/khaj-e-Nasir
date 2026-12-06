package live

import (
	"context"
	"fmt"
	"log/slog"
	"strings"

	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/timex"
	"khajenasir-man/internal/platform/livekit"
	"khajenasir-man/internal/platform/logx"
)

// HandleWebhook processes one verified LiveKit webhook event.
func (s *Service) HandleWebhook(ctx context.Context, ev *livekit.WebhookEvent) error {
	switch ev.Event {
	case "participant_joined", "participant_left":
		return s.onParticipant(ctx, ev)
	case "egress_started", "egress_updated", "egress_ended":
		return s.onEgress(ctx, ev)
	}
	return nil
}

// onParticipant logs joins/leaves and starts the recording when the teacher joins.
func (s *Service) onParticipant(ctx context.Context, ev *livekit.WebhookEvent) error {
	sessionID := sessionOfRoom(ev.Room.Name)
	userID := userOfIdentity(ev.Participant.Identity)
	if sessionID == "" || userID == "" {
		return nil
	}
	kind := "joined"
	if ev.Event == "participant_left" {
		kind = "left"
	}
	if err := s.joins.Insert(ctx, &domain.LiveJoinLog{SessionID: sessionID, UserID: userID, Event: kind, At: timex.Now()}); err != nil {
		return err
	}
	if kind != "joined" {
		return nil
	}
	sess, err := s.sessions.Get(ctx, sessionID)
	if err != nil {
		return nil
	}
	course, err := s.courses.Get(ctx, sess.CourseID)
	if err != nil {
		return nil
	}
	if userID == sess.TeacherID || contains(course.TeacherIDs, userID) {
		return s.ensureRecording(ctx, sess)
	}
	return nil
}

// contains reports whether list holds v.
func contains(list []string, v string) bool {
	for _, x := range list {
		if x == v {
			return true
		}
	}
	return false
}

// ensureRecording starts the automatic room-composite recording once per session.
func (s *Service) ensureRecording(ctx context.Context, sess *domain.Session) error {
	exists, err := s.recs.Exists(ctx, bson.M{"sessionId": sess.ID, "status": bson.M{"$in": []string{domain.RecRecording, domain.RecReady}}})
	if err != nil || exists {
		return err
	}
	now := timex.Now()
	rel := fmt.Sprintf("%s/%s-%d.mp4", sess.CourseID, sess.ID, now.Unix())
	rec := &domain.Recording{SessionID: sess.ID, CourseID: sess.CourseID, FilePath: rel, Status: domain.RecRecording, StartedAt: &now}
	if err := s.recs.Insert(ctx, rec); err != nil {
		return err
	}
	egressID, err := s.lk.StartRoomCompositeEgress(ctx, roomName(sess.ID), strings.TrimRight(s.cfg.EgressDir, "/")+"/"+rel)
	if err != nil {
		logx.IfErr(s.recs.Update(ctx, rec.ID, bson.M{"status": domain.RecFailed}), "could not mark the recording as failed")
		slog.Error("live: starting the recording failed", "session", sess.ID, "err", err)
		return nil
	}
	return s.recs.Update(ctx, rec.ID, bson.M{"egressId": egressID})
}

// onEgress updates the recording after LiveKit reports egress progress.
func (s *Service) onEgress(ctx context.Context, ev *livekit.WebhookEvent) error {
	id := ev.EgressInfo.EgressID
	if id == "" {
		return nil
	}
	rec, err := s.recs.FindOneOrNil(ctx, bson.M{"egressId": id})
	if err != nil || rec == nil {
		return err
	}
	set := bson.M{}
	switch ev.EgressInfo.Status {
	case "EGRESS_COMPLETE":
		set["status"], set["endedAt"] = domain.RecReady, timex.Now()
		if len(ev.EgressInfo.FileResults) > 0 {
			f := ev.EgressInfo.FileResults[0]
			set["size"], set["durationSec"] = int64(f.Size), int64(f.Duration)/1_000_000_000
			if f.Filename != "" {
				rel := strings.TrimPrefix(f.Filename, strings.TrimRight(s.cfg.EgressDir, "/")+"/")
				set["filePath"] = strings.TrimPrefix(rel, "/")
			}
		}
	case "EGRESS_FAILED", "EGRESS_ABORTED", "EGRESS_LIMIT_REACHED":
		set["status"], set["endedAt"] = domain.RecFailed, timex.Now()
	default:
		return nil
	}
	if err := s.recs.Update(ctx, rec.ID, set); err != nil {
		return err
	}
	if set["status"] == domain.RecReady {
		return s.sessCol.Update(ctx, rec.SessionID, bson.M{"recordingId": rec.ID})
	}
	return nil
}
