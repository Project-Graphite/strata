# Configuration

Configuration is the set of environment variables the Strata server reads, the site settings stored in the database, and the locations where the server keeps files.

The server validates its environment when it starts. A missing or invalid value stops the process with `Missing or invalid settings: <names>`. Empty values are treated as unset by the validation.

## Required variables

| Name | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `DATABASE_URL` | string | none | PostgreSQL URL. Must start with `postgres://` or `postgresql://`. |
| `AUTH_ACCESS_TOKEN_SECRET` | string | none | Secret that signs access tokens (HS256). At least 32 characters. |
| `AUTH_TRUSTED_ORIGINS` | string | none | Comma-separated list of `http://` or `https://` origins allowed by CORS, for example `https://a.example,https://b.example`. |
| `DATA_ENCRYPTION_KEY` | string | none | 32 random bytes encoded as base64 (44 characters ending in `=`). Seals stored secrets. |
| `APP_URL` | URL | none | Public URL of the app. Used to build links in emails. `http` or `https`, with protocol. |
| `DEFAULT_FROM_EMAIL` | string | none | The `From` address of outgoing email. |

## Optional variables

| Name | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `NODE_ENV` | `development`, `production`, `test` | unset | `production` enables JSON logs and the production checks below. |
| `PORT` | integer 1 to 65535 | `3000` | Port the server listens on (on `0.0.0.0`). |
| `TRUST_PROXY` | integer 0 to 5 | `1` | Number of trusted proxy hops for `X-Forwarded-For`. `0` ignores the header and uses the socket address. |
| `REDIS_URL` | URL | `redis://localhost:6379` | Redis URL (`redis://` or `rediss://`). Required when `NODE_ENV` is `production`. |
| `FILES_ROOT` | absolute path | `/data/files` | Directory for uploaded files. |
| `IP_HASH_SALT` | string | derived from `DATA_ENCRYPTION_KEY` | Salt for hashing client IP addresses. At least 32 characters when set. |
| `SIGNUP_MODE` | `open`, `invite`, `closed` | `open` | Who may create an account. See [Host it yourself](installation.md#host-it-yourself). |
| `INVITED_EMAILS` | string | unset | Comma-separated addresses that may register while `SIGNUP_MODE` is `invite`. |
| `EMAIL_HOST` | string | unset | SMTP host. When unset, email delivery is off and operations that must send email fail with `Email delivery is not configured`. |
| `EMAIL_PORT` | integer 1 to 65535 | `587` | SMTP port. Port `465` uses implicit TLS. |
| `EMAIL_HOST_USER` | string | unset | SMTP user. When set, STARTTLS is required on ports other than 465. |
| `EMAIL_HOST_PASSWORD` | string | unset | SMTP password, used with `EMAIL_HOST_USER`. |
| `VAPID_PUBLIC_KEY` | string | unset | Web push public key (URL-safe base64, 87 characters). |
| `VAPID_PRIVATE_KEY` | string | unset | Web push private key (URL-safe base64, 43 characters). |
| `VAPID_SUBJECT` | string | unset | Web push contact, a `mailto:` or `https://` address. |
| `SENTRY_DSN` | URL | unset | HTTPS DSN for Sentry error reporting. |
| `METRICS_TOKEN` | string | unset | Bearer token for `GET /api/v1/metrics`. At least 32 characters. Without it the endpoint returns `404`. |
| `GOOGLE_CLIENT_ID` | string | unset | Google OAuth client ID, ending in `.apps.googleusercontent.com`. Turns on Google sign-in and Calendar sync. |
| `GOOGLE_CLIENT_SECRET` | string | unset | Google OAuth client secret, at least 16 characters. Required when `GOOGLE_CLIENT_ID` is set. |
| `GOOGLE_API_KEY` | string | unset | Google API key for the Drive picker (Drive import). |
| `GOOGLE_APP_ID` | digits | unset | Google Cloud project number for the Drive picker. |

`EMAIL_HOST_USER` and `EMAIL_HOST_PASSWORD` are read by the mail service and are not part of the startup validation.

### Production checks

When `NODE_ENV` is `production`:

- `REDIS_URL` is required.
- The server refuses to start if `AUTH_ACCESS_TOKEN_SECRET`, the decoded `DATA_ENCRYPTION_KEY` or `IP_HASH_SALT` contains `change-me`.

### Frontend development server

| Name | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `VITE_API_ORIGIN` | URL | `http://localhost:3000` | Target of the Vite `/api` proxy (WebSocket proxying enabled). Set to `http://app:3000` by `compose.yaml`. |

### Local stack values

`compose.yaml` sets development values for the `app` service: `DATABASE_URL`, `REDIS_URL`, `AUTH_TRUSTED_ORIGINS` (`http://localhost:4104,http://localhost:4102`), `APP_URL` (`http://localhost:4104`), `DEFAULT_FROM_EMAIL`, `EMAIL_HOST` (`mailpit`) and `EMAIL_PORT` (`1025`). `AUTH_ACCESS_TOKEN_SECRET`, `DATA_ENCRYPTION_KEY` and the four `GOOGLE_*` variables are read from the host environment, with development defaults for the first two. These defaults are rejected in production.

## Site settings

Admins change site settings through `PATCH /api/v1/admin/site`. Anyone can read them through `GET /api/v1/site`.

| Name | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `inviteOnly` | boolean | `false` | Restricts registration to invitations, on top of `SIGNUP_MODE`. |
| `fileQuotaMb` | integer | `150` | File storage quota per user, in megabytes. |

## Files and locations

| Location | Purpose |
| :--- | :--- |
| `FILES_ROOT` (default `/data/files`) | Uploaded files. |
| `app/server/prisma/schema.prisma` | Database schema. |
| `app/server/prisma/migrations/` | Prisma migrations, applied by `npm run prisma:migrate:deploy`. |
| `android/app/build.gradle.kts` | Android build configuration (app id `app.projectgraphite.strata`). |

## Server limits

| Limit | Value |
| :--- | :--- |
| Upload size | 25 MB per file |
| Page document size | 5 MB |
| Live updates streams | 5 per user, each closed after 15 minutes |
| Refresh session lifetime | 30 days |
| Access token (JWT) lifetime | 15 minutes |
| Personal access token lifetime | 1 to 365 days |
