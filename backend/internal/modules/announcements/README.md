# announcements

One-way notices (separate from chat).

- Scope `org` (everyone) or `course` (members, their guardians and teachers). Monitors may publish for their course (`announcements.manage`, course scope).
- Publishing creates in-app notifications for the audience; optional `expiresAt`; `pinned` ones sort first.
- `GET /v1/announcements` returns what the caller may see (org-wide + own courses); staff with org-level rights see all.
