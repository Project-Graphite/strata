# Configuration

The server reads its settings from environment variables and validates them when it starts. A missing or invalid value stops the server with a message naming the setting.

## Required

| Variable | What it is |
| :--- | :--- |
| `DATABASE_URL` | PostgreSQL connection URL (`postgres://` or `postgresql://`) |
| `AUTH_ACCESS_TOKEN_SECRET` | secret for access tokens, at least 32 characters |
| `AUTH_TRUSTED_ORIGINS` | comma-separated list of allowed origins, used for CORS |
| `DATA_ENCRYPTION_KEY` | 32 random bytes in base64 |
| `APP_URL` | public URL of the app |
| `DEFAULT_FROM_EMAIL` | the From address on outgoing mail |

In production `REDIS_URL` is also required, and the server refuses to start while `AUTH_ACCESS_TOKEN_SECRET`, `DATA_ENCRYPTION_KEY` or `IP_HASH_SALT` still hold the development defaults.

## Optional

| Variable | What it is |
| :--- | :--- |
| `NODE_ENV` | `development`, `production` or `test` |
| `PORT` | port the server listens on |
| `TRUST_PROXY` | number of trusted proxy hops, 0 to 5 |
| `REDIS_URL` | Redis URL for rate limits and caches |
| `FILES_ROOT` | absolute path for uploaded files |
| `IP_HASH_SALT` | salt for hashing client IPs, at least 32 characters |
| `EMAIL_HOST`, `EMAIL_PORT` | SMTP server for outgoing mail |
| `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT` | web push keys and contact |
| `SENTRY_DSN` | error reporting |
| `METRICS_TOKEN` | token that protects the metrics endpoint, at least 32 characters |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Google sign-in and Calendar sync |
| `GOOGLE_API_KEY`, `GOOGLE_APP_ID` | Google Drive import |

`GOOGLE_CLIENT_SECRET` is required once `GOOGLE_CLIENT_ID` is set.

The frontend dev server reads `VITE_API_ORIGIN`, the address its `/api` proxy forwards to.

Back to the [docs home](README.md).