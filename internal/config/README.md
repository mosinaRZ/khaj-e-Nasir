# config

Environment-based configuration (`Load`). All variables are listed with comments in `.env.example`.
Production (`APP_ENV=production`) refuses to start with a `JWT_SECRET` shorter than 32 bytes; development generates an insecure default.
