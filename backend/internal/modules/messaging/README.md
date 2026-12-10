# messaging

Simple one-to-one **chat** (not a ticket workflow).

- Collections: `conversations` (two participants, optional `onBehalfOf` student), `messages`, `conversation_reads` (read markers for unread counters).
- **Who can write to whom**: head/manager/teacher (`chat.start_any`, course scope covers their students) may start a chat with their people; students and guardians (`chat.start_staff`) only with teachers/managers/head. A guardian can write on behalf of a child; the sender is always visible.
- Realtime: each message is pushed over the SSE stream (`event: message`) and stored as an in-app notification; the client can also poll `GET /v1/conversations`.
- `GET /v1/admin/conversations/{id}/messages` (`chat.moderate`) for moderation.
- Messages are limited to 4000 characters; there are no attachments (keep it simple).
