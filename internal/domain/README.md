# domain

Persisted entity types, enums and permission keys shared across modules.

- **No business logic.** Only data definitions, constants and tiny helpers.
- Every entity embeds `mongox.Base` (ID, timestamps, soft delete, version).
- `collections.go` lists all collection names; `perms_*.go` lists permission keys
  (the catalogue with scopes lives in `modules/rbac`).
- Money is always `int64` **rials**. Instants are UTC; Jalali is derived only for display/reports.
