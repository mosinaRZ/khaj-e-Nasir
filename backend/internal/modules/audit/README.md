# audit

Immutable audit trail. Other modules call `Service.Record(ctx, action, entity, id, before, after)`.

- Collection: `audit_logs` (never updated or deleted).
- Actor, impersonator, IP, session and request ID are taken from the request context.
- Endpoint: `GET /v1/audit` (`audit.view`) with filters `actorId, entity, entityId, action, from, to`.
- Writes never fail the business operation; failures are logged.
