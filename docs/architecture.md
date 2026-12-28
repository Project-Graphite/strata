# Architecture

Strata runs as a single NestJS server that serves the React web app and the HTTP API, backed by PostgreSQL, Redis and a files volume.

![Architecture diagram: web and Android clients call one NestJS server, which uses PostgreSQL, Redis, a files volume, SMTP email and optional Google APIs](images/architecture.png)

## Components

| Component | Technology | Responsibility |
| :--- | :--- | :--- |
| Web app | React, Vite | The user interface. Ships a service worker and an offline outage page. |
| Android app | Kotlin, Jetpack Compose (`android/`) | Native client for the same API. Works offline, syncs queued changes when reconnected, receives push notifications, captures bank texts and payment notifications, and updates automatically from GitHub releases. |
| Server | NestJS on Node.js | Serves the built frontend, the API under `/api/v1`, a WebSocket endpoint and a Server-Sent Events stream. |
| Database | PostgreSQL, Prisma | All durable data. |
| Cache and limits | Redis | Rate limit counters, sign-in attempt counters, caches. |
| File store | A directory (`FILES_ROOT`) | Uploaded files. |
| Mail | SMTP through `nodemailer` | Verification, reset and notification email. |
| Google | Google APIs (optional) | Sign-in, Calendar sync and Drive import. |

## Server modules

The server has one module per area under `app/server/src`: `auth`, `access-tokens`, `users`, `spaces`, `invitations`, `items`, `tasks`, `events`, `calendar`, `notes`, `files`, `spending`, `subscriptions`, `share-links`, `google`, `realtime`, `changes`, `jobs`, `search`, `inbox`, `webhooks` and others. Pages, tasks, events, boards, files, lists, bookmarks, goals, people, recipes and folders are stored as items, which lets spaces, trash, tags, links and share links work across them.

## Request path

1. `app/server/src/main.ts` sets the `/api/v1` prefix, security headers, `Cache-Control: no-store` on `/api`, cookie parsing, a global validation pipe and CORS for `AUTH_TRUSTED_ORIGINS`.
2. Two global guards run on each route: `JwtAuthGuard` (authentication) and `RateLimitGuard`. A global interceptor caches `POST` responses in Redis when an `Idempotency-Key` header is sent, returning the saved response on retries.
3. Requests that are not under `/api` are served from the built frontend: hashed assets with long-lived caching and brotli where available, and `index.html` for every other path.

## Authentication

- Browsers hold a short-lived access token (JWT, 15 minutes) and an HTTP-only refresh cookie named `strata_refresh`, scoped to `/api/v1/auth`.
- Scripts use personal access tokens that start with `strata_pat_`. A token carries scopes and can be pinned to one Space. See [Reference](reference/README.md).

## Data

- **PostgreSQL** holds everything durable. The schema is `app/server/prisma/schema.prisma` and migrations are in `app/server/prisma/migrations`. See [Data model](reference/data-model.md).
- **Redis** holds rate limit counters, caches, topic counters and cached idempotent responses. If Redis is unavailable, rate limiting falls back to in-memory counters, the change stream omits topic counters and retried requests execute again.
- **Files volume** holds uploads, mounted at `/data/files` in production.

## Live updates

- **Co-editing**: pages are Yjs documents served by Hocuspocus over a WebSocket at `/api/v1/realtime`. The server stores document state, keeps versions and broadcasts title changes and presence.
- **Change stream**: `GET /api/v1/me/changes` is a Server-Sent Events stream with a heartbeat every 25 seconds. A stream closes after 15 minutes, and a user can hold 5 at once.
- **Topic counters**: Redis keeps a counter per user and topic. The stream sends them on connect so reconnecting clients refetch only the topics that changed.

## Background work

The server runs two timers in the same process: a job runner for queued jobs such as webhook deliveries, and a maintenance scheduler that runs scheduled maintenance tasks every 5 minutes.
