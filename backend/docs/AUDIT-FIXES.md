# Audit fixes (14 findings)

What changed for each finding, and what to know when deploying.

| # | Finding | Fix |
|---|---------|-----|
| 1 | Account takeover through phone change / deactivate | New account hierarchy (`rbac.CanManageUser`, `internal/modules/rbac/hierarchy.go`) is enforced by `PATCH /v1/users/{id}`, activate/deactivate and photo upload: the head manages anyone, everybody else only users whose permissions are a subset of their own, nobody edits their own account (except the head), nobody deactivates themselves. A changed phone number revokes every session of the account (`user.phone_changed` event). Duplicates now answer 409. |
| 2 | Impersonation without hierarchy | `rbac.CanImpersonate`: the head can never be impersonated, the actor must hold every permission of the target. An impersonation token cannot start another impersonation (checked in the handler and the service). Fails closed when no hierarchy is wired. |
| 3 | Refresh token never expires | `REFRESH_TTL` is enforced (`AuthSession.RefreshExpiresAt`, sliding on every rotation; legacy sessions fall back to last activity + TTL). Rotation is a conditional update, so two parallel refreshes with the same token cannot both win. |
| 4 | Soft delete vs unique indexes | `mongox.UniqueLive` puts `deletedAt` into the key. Used for guardian links, absence notices and role keys. `EnsureIndexes` creates the new index and drops the legacy one on start-up. |
| 5 | Overpayment | The check runs inside the payment transaction, which first writes the fee document, so concurrent payments conflict and the loser is retried. `feeId` is now required, the fee must belong to the student and the installment to the fee. |
| 6 | Stuck SMS rows | `sms.recoverStuck` (every minute): rows in `sending` for more than 5 minutes go back to the queue, or to `failed` when out of attempts. Delivery is at-least-once. |
| 7 | Tests | New unit tests for rbac hierarchy, auth helpers and impersonation chain, httpx (decode, pagination, authz), mongox, users, sms, attendance, payroll, config, pwhash, secure and logx. CI runs gofmt, vet, race tests and govulncheck. |
| 8 | OTP | Newest code only, attempts counted and limited by one atomic `findOneAndUpdate`, code consumed by a conditional update; a new code invalidates older ones. |
| 9 | Lockout / enumeration | Failure counter is atomic. Before the password is verified every failure is the same `invalid_credentials` and takes the same time (`pwhash.Burn`). OTP delivery runs in the background so status and timing do not depend on the account. |
| 10 | Duplicate = 500 | `Update`, `Raw` and `Save` map duplicate-key errors to 409 `duplicate`. |
| 11 | Multi-step operations | Transactions for bulk SMS batch creation and approval, user + guardian link, attendance submissions (notifications are sent after commit) and payroll decisions (all lines validated first; rejected/edited lines are final). |
| 12 | Offline sync | Attendance edits older than the stored record are skipped (`stale` counter in the response); an implausible future client clock is ignored. See `docs/SYNC.md`. |
| 13 | Deployment | Pinned image versions, MongoDB and Redis with passwords (key file for the replica set, `deploy/gen-secrets.sh`), `go.sum` mandatory in the image build, encrypted backups plus a server-side cron script, CI workflow, `EXPOSE_DOCS=false` and `CORS_ORIGINS` empty by default (wildcard rejected outside development). |
| 14 | Smaller items | `APP_ENV` defaults to `production` and unknown values refuse to start; audit trail masks national ID and keeps only the birth year; `Decode` rejects unknown fields and hides decoder messages; page depth capped at 100 000 rows (also in `FindPage`); edited payroll amounts are bounded and sign-checked; only the host can publish in LiveKit; the session cache is pruned; ignored errors in notifications and bookkeeping are now logged (`internal/platform/logx`); misaligned struct and const blocks were re-aligned. |

## Behaviour changes that clients and operators must know

* `POST /v1/finance/payments`: `feeId` is required.
* JSON bodies with unknown fields are rejected with 400 (a typo is no longer ignored).
* Password login: pending/unknown/inactive accounts get the same 401 `invalid_credentials` until the password is proven; OTP request always answers 204.
* Attendance push/record responses have a new `stale` counter; `clientTime` is always filled in.
* Students join live rooms as listeners (data channel only); only hosts publish audio/video.
* `APP_ENV` must be set (`production`, `development` or `test`); production needs `JWT_SECRET` and explicit `CORS_ORIGINS`.
* docker-compose needs `MONGO_ROOT_USER/PASSWORD`, `REDIS_PASSWORD` and `deploy/secrets/mongo-keyfile` (run `deploy/gen-secrets.sh`). **An existing MongoDB volume created without authentication must be migrated** (create the root user first, or restore a dump into the new instance).

## Things that could not be done offline

* `go.sum` has to be generated once with network access: `make tidy`, then commit it.
* The code was reviewed and statically checked (`make check`) but not compiled in the environment where the fixes were written. Run `gofmt -l .`, `go vet ./...` and `go test ./...` first (`make fmt vet test`).
* Verify that the pinned image tags in `.env.example` exist in your registry/mirror.
