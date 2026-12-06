# recordings

Access to recorded live classes and the retention policy.

- Recordings are created by the `live` module (LiveKit egress). Files are written by the egress container into `RECORDINGS_DIR`.
- **Who can watch/download**: all members of the course (`recordings.view` / `recordings.download`, course or self scope), staff by role. Streaming and downloads support HTTP Range (seek/resume). There are no public links.
- **Retention (confirmed)**: files are deleted **one week (setting) after the last session of the course**. The course, sessions, attendance and the `Recording` metadata (status `purged`) remain.
- Two persistent jobs per course (`jobs`): `recording_purge` at `lastSessionEnd + retention` and `recording_purge_notice` 48 h earlier (in-app notice to students and guardians). Both are recomputed whenever the course's sessions change; a purge job re-validates the time before deleting.
- `DELETE /v1/recordings/{id}` (`recordings.purge`) deletes a single file immediately.
- Disk planning: about 400-800 MB per recorded hour (720p); see `docs/ARCHITECTURE.md`.
