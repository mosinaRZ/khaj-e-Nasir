# rbac

Roles, scoped permissions and the authorization decision `Can(ctx, userID, perm, target)`.

**Model**
- `roles`: named permission sets (`*` = everything; only the head role has it).
- `role_assignments`: user + role + **scope** (`org` | `course` + id | `self`).
- `direct_grants`: a single permission + scope for one user.
- Catalogue (`catalog_*.go`): every permission with its allowed scopes and a *sensitive* flag.

**Decision rules**
- `org` scope covers any target. `course` scope covers that course (and its members as `person` targets).
- `self` scope covers the user's own data (and children's, for guardians), courses they/their children belong to, and org-level targets only for permissions flagged `selfOrg` (e.g. leaderboard).
- **Anti-escalation:** nobody can assign a role/permission they do not hold for the same target; only the head can use `*`; the last head cannot be removed.
- Decisions are cached per user for 15 s and invalidated on every change.

**Automation**
- `user.created` -> students/guardians get their `self` role.
- `courses` calls `EnsureAssignment` / `RemoveAssignments` for teachers and monitors (course scope).

**Endpoints**: permissions catalogue, role CRUD, assignments, grants, `GET /v1/users/{id}/access`.
Default roles are created by `Seed` only when missing (head edits survive restarts).
