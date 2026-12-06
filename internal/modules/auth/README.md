# auth

Authentication, sessions and device management.

**Flows**
1. A staff member creates the user (`users`), which sends nothing yet. The user requests an OTP (`purpose=activate`), then calls `/v1/auth/activate` with the code and a new password.
2. Login: phone + password (`/v1/auth/login`) or phone + OTP (`/v1/auth/login/otp`).
3. Access token: HS256 JWT, 15 min (`sub`, `sid`, optional `imp`). Refresh token: opaque `<sessionId>.<secret>`, **rotating**; reuse of an old refresh token revokes the session.
4. Every request re-checks that the session is active and the user enabled (10 s cache).

**Rules**
- OTP: 6 digits, 2 min TTL, max 5 attempts, 1 request/min and 5/hour per phone; the API never reveals whether a phone exists.
- Lockout: 5 failed passwords -> locked 15 min (`security.lockouts.manage` can unlock).
- **Max 3 devices** (setting). A 4th login returns `409 device_limit` with the device list; the client retries with `replaceDeviceId` + an OTP (`purpose=device_replace`; for OTP login the login code itself is enough).
- Password change/reset logs out other devices. Deactivated users lose all sessions (event `user.deactivated`).
- Unusual-IP logins (new /24 prefix) are flagged and audited.
- Impersonation (`users.impersonate`): 30 min token, no refresh token, audited with both identities.

Collections: `credentials`, `otps` (TTL), `auth_sessions`, `login_events`.
