# ads

Course posters for the home page (also for logged-out visitors).

- `GET /v1/public/ads` and `GET /v1/public/ads/{id}/image` are **public** (rate limited) and expose only title, subtitle, contact number and image URL.
- Management (`ads.manage`): CRUD, activation, order, date window, image upload (JPEG/PNG/WebP, 2 MiB).
- **No online enrollment**: the poster shows a contact number; registration is done in person (agreed scope).
