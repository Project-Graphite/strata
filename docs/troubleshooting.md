# Troubleshooting

Troubleshooting lists known symptoms of Strata, their causes and their resolutions, each tied to the server's behaviour.

## Startup

| Symptom | Cause | Resolution |
| :--- | :--- | :--- |
| The server exits with `Missing or invalid settings: <names>` | The named environment variables are missing or fail validation. | Set them as described in [Configuration](configuration.md). |
| The server exits with `AUTH_ACCESS_TOKEN_SECRET, DATA_ENCRYPTION_KEY or IP_HASH_SALT still hold the development defaults` | `NODE_ENV` is `production` and a secret contains `change-me`. | Generate real secrets. `DATA_ENCRYPTION_KEY` is 32 random bytes in base64. |
| `REDIS_URL` is reported as invalid in production | `REDIS_URL` is required when `NODE_ENV` is `production` and must start with `redis://` or `rediss://`. | Set `REDIS_URL`. |
| `GOOGLE_CLIENT_SECRET` is reported as invalid | `GOOGLE_CLIENT_ID` is set without a secret of at least 16 characters. | Set `GOOGLE_CLIENT_SECRET`, or unset `GOOGLE_CLIENT_ID`. |
| `GET /api/v1/ready` returns `503 Database is unavailable` | PostgreSQL does not answer a `SELECT 1`. | Check `DATABASE_URL` and the database. |
| `GET /api/v1/ready` returns `503 Redis is unavailable` | Redis does not answer a `PING`. | Check `REDIS_URL` and Redis. |
| `GET /api/v1/metrics` returns `404` | `METRICS_TOKEN` is not set. | Set `METRICS_TOKEN` (at least 32 characters). |
| `GET /api/v1/metrics` returns `401` | The `Authorization` header does not equal `Bearer <METRICS_TOKEN>`. | Send the configured token. |

## Browser and network

| Symptom | Cause | Resolution |
| :--- | :--- | :--- |
| The browser blocks API calls with a CORS error | The page origin is not in `AUTH_TRUSTED_ORIGINS`. | Add the origin, with scheme and port and without a trailing path. |
| Every client appears to share one IP address, or rate limits hit all users together | `TRUST_PROXY` does not match the number of proxies in front of the server. | Set `TRUST_PROXY` to the number of proxy hops. `0` ignores `X-Forwarded-For`. |
| `429 Too many requests. Try again later.` | A rate limit was exceeded. | Wait for the number of seconds in the `Retry-After` header. See [Reference](reference/README.md#rate-limits). |
| `429 Too many open live update streams` | The user holds 5 `GET /api/v1/me/changes` streams. | Close another tab. |

## Email and sign-in

| Symptom | Cause | Resolution |
| :--- | :--- | :--- |
| `Email delivery is not configured` | `EMAIL_HOST` is not set. | Set `EMAIL_HOST` and the related variables. In the local stack, `mailpit` is configured and catches mail at `http://localhost:4125`. |
| Google sign-in is not offered | `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` are not set. | Set both. |
| Google Drive import does not open the picker | `GOOGLE_API_KEY` or `GOOGLE_APP_ID` is not set. | Set both. |

## API access

| Symptom | Cause | Resolution |
| :--- | :--- | :--- |
| `403 Access tokens cannot be used for this. Sign in instead.` | The route has no scope in the [reference tables](reference/README.md#authentication) and accepts sessions only. | Call the route with a signed-in session. |
| `403 This token needs the <scope> scope` | The personal access token lacks the scope the route requires. | Edit the token's scopes, or create a token with the scope. |
| `403 Only admins can do this` | The route requires the `admin` or `system_manager` role. | Grant the role with `npm run admin:grant`. See [Development](development.md#commands). |
| `409 You can have 20 tokens at once` | The user holds 20 active access tokens. | Revoke a token. |
| `409 You can have 10 webhooks` | The user holds 10 webhooks. | Delete a webhook. |

## Files

| Symptom | Cause | Resolution |
| :--- | :--- | :--- |
| `Files can be at most 25 MB` | The upload exceeds 25 MB. | Upload a smaller file. |
| `Strata cannot keep this kind of file` (`415`) | Only images, PDFs, plain text, Office documents and zip files are accepted. | Convert or archive the file. |
| `This would take you over your <n> MB of file storage` (`413`) | The upload would exceed the user's quota (`fileQuotaMb`, 150 MB by default). | Delete files and empty the trash, or raise `fileQuotaMb` through `PATCH /api/v1/admin/site`. |

## Development

| Symptom | Cause | Resolution |
| :--- | :--- | :--- |
| The `Integration` CI job fails on `prisma migrate diff` | `schema.prisma` changed without a matching migration. | Run `npm run prisma:migrate:dev` and commit the migration. |
| The `Android APK` CI job fails on `READ_SMS` | The `play` flavour requests `READ_SMS`, or the `sideload` flavour does not. | Only the `sideload` flavour may request `READ_SMS`. |
