# appmeta

Forced-update infrastructure (confirmed requirement) and server time.

- `GET /v1/app/config?platform=android&version=1.4.0` (public) returns `forceUpdate`, `updateAvailable`, `minVersion`, `latestVersion`, `updateUrl`, `apiVersion`, `serverTime`.
- **Gate middleware**: every `/v1/*` request carrying `X-App-Platform` and `X-App-Version` below the platform's minimum version gets `426 upgrade_required` (with `minVersion`/`updateUrl` in `details`). The config, public and webhook routes are exempt so clients can always discover the update.
- Minimum/latest versions and update URLs (Cafe Bazaar, Myket, direct APK) are edited by the head in `PUT /v1/settings` (`minAppVersion`, `latestAppVersion`, `updateUrl`, keyed by platform: `android`, `web`).
- Because the app is offline-first, keep API changes additive within `/v1` and raise `minAppVersion` only when a breaking change ships; a breaking change gets a new `/v2` prefix.
