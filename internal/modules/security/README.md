# security

Security dashboard for the head (`security.dashboard.view`).

- **Overview**: failed/successful logins (24 h, 7 d), unusual-IP logins, top failing IPs, locked accounts, active session count, recent logins and recent permission/role/ban/impersonation changes (from the audit log).
- **Actions**: force-logout any session (`security.sessions.revoke`), unlock an account (`security.lockouts.manage`). Both are audited.
- Data sources: `login_events` (written by `auth`), `auth_sessions`, `credentials`, `audit_logs`.
