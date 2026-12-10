# live

LiveKit integration (self-hosted; see `deploy/`).

- **Join** `POST /v1/sessions/{id}/live/join`: online sessions only; room open from 15 min before start to 30 min after end; students must be course members and not banned; teachers/managers (`live.host`) join as hosts (room admin) and move the session to `in_progress`. Token identity `u:{userId}`, room `s-{sessionId}`, TTL 6 h. Response carries `recordingNotice: true` (clients must show the recording notice before joining).
- **Moderation**: `kick`, `mute` (`live.moderate`); `end` closes the room and marks the session held.
- **Bans** (`live.ban`): by period (`until`), number of sessions, or indefinite; scope `live` | `exam` | `all`; per course or global. A new ban immediately removes the user from running sessions. Session-count bans are consumed once per session. `IsBannedFromExams` is exposed for the future exam system.
- **Recording**: when the teacher's `participant_joined` webhook arrives, a room-composite egress (speaker layout, 720p preset) starts automatically and writes MP4 to the egress output directory. `egress_ended` updates the `Recording` (status, size, duration, path). Attendance is never derived from join logs (they are informational).
- **Webhook** `POST /v1/live/webhook` (public, authenticated by the signed `Authorization` token + body hash). Configure the URL in `deploy/livekit.yaml`.
- LiveKit's JSON field names follow its protobuf API: verify `StartRoomCompositeEgress` / webhook shapes against the LiveKit version you deploy.
