# pkg

Small, dependency-light helpers (each with tests where logic is non-trivial).

| Package | Purpose |
|---|---|
| `idgen` | 32-char sortable unique IDs |
| `timex` | UTC "now" (overridable), Asia/Tehran helpers (`CombineTehran`, `TehranDate`) |
| `jalali` | Gregorian<->Jalali conversion, Jalali month ranges (Tehran time) |
| `persian` | Persian digits and money formatting (`۱٬۲۳۴٬۵۶۷`) |
| `phone` | Normalise Iranian mobile numbers to `09XXXXXXXXX` |
| `nationalid` | National ID check-digit validation |
| `pwhash` | Argon2id password hashing |
| `jwtx` | Minimal HS256 JWT (access tokens, LiveKit tokens) |
| `secure` | Random tokens, OTP digits, SHA-256, constant-time compare |
