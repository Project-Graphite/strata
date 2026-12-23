# Deployment

Deployment describes how Strata is built into a container image and run in production.

## Image

`app/Dockerfile` builds the image in stages. Dependencies are installed, the frontend and server are built, and the final stage (`server`, based on `node:26-alpine`) receives the production `node_modules`, the generated Prisma client, `server/dist`, `frontend/dist`, and the Prisma configuration, schema and migrations.

| Property | Value |
| :--- | :--- |
| Base image | `node:26-alpine` |
| `NODE_ENV` | `production` (set in the image) |
| User | `node` |
| Exposed port | `3000` |
| Files directory | `/data/files`, created and owned by `node` |
| Start command | `sh -c "npm run prisma:migrate:deploy && exec node server/dist/main.js"` |

The container applies pending database migrations on every start, then runs the server. The server serves the built frontend and the API on the same port.

Build the production image locally with:

```bash
docker build --target server app
```

## Runtime requirements

| Requirement | Detail |
| :--- | :--- |
| PostgreSQL | Reached through `DATABASE_URL`. |
| Redis | Required in production (`REDIS_URL`). |
| Files volume | A writable volume mounted at `/data/files`, or any absolute path set in `FILES_ROOT`. |
| Environment | The variables in [Configuration](configuration.md). The server refuses to start with the development secrets. |
| Reverse proxy | Set `TRUST_PROXY` to the number of proxy hops in front of the server (default `1`). |
| SMTP | `EMAIL_HOST` and related variables for verification and notification email. |

## Ports

| Port | Use |
| :--- | :--- |
| `3000` | HTTP: frontend, `/api/v1`, the WebSocket at `/api/v1/realtime`. Configurable with `PORT`. |

## Health checks

The image does not define a `HEALTHCHECK`. Two public endpoints are available for orchestrators and load balancers.

| Endpoint | Checks |
| :--- | :--- |
| `GET /api/v1/health` | The process responds. |
| `GET /api/v1/ready` | PostgreSQL and Redis both respond. Returns `503` otherwise. |

## Metrics and error reporting

- `GET /api/v1/metrics` serves Prometheus metrics when `METRICS_TOKEN` is set. Scrapers send `Authorization: Bearer <METRICS_TOKEN>`.
- `SENTRY_DSN` turns on Sentry error reporting.
- In production, logs are written as JSON.

## Backups

State lives in PostgreSQL and the files volume. Back up both.

The `integration` job of the repository's CI verifies the database backup procedure: it takes a `pg_dump -Fc` archive, lists it with `pg_restore --list`, restores it into an empty database with `pg_restore --exit-on-error --no-owner` and compares the row counts of every table.

## Releases

| Event | Workflow | Result |
| :--- | :--- | :--- |
| Push to `main` | `Main` | Runs checks and integration tests, then builds and pushes images and deploys through the organisation's reusable workflows. |
| Push of a tag starting with `v` | `Release` | Calls the organisation's reusable release workflow. Builds the signed Android APK and attaches it to every release as `strata.apk`, which installed apps update from. |

The Android version code is computed from the tag as `(major * 10000 + minor * 100 + patch) * 10`. The release job signs the APK with the keystore from `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`, and fails when the keystore secret is missing.

`GET /.well-known/assetlinks.json` names the Android app and its release certificate, so Google sign-in can return to the app. The released app does this for `strata.project-graphite.com` only.
