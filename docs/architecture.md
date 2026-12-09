# Architecture

![Architecture diagram: web and Android clients call one NestJS server, which uses PostgreSQL, Redis, a files volume, SMTP email and optional Google APIs](images/architecture.png)

## One container

The production image runs a single Node process. It serves the built frontend (static assets, brotli-compressed where available) and the API under `/api/v1`. On start it runs Prisma migrations, then starts the server.

## Clients

- **Web**: a React app built with Vite. It ships a service worker and an offline outage page.
- **Android**: a Capacitor project in `app/frontend/android` that wraps the same frontend and adds capture of bank texts and payment notifications.

## Server modules

The server is a NestJS application with one module per area: `auth`, `tasks`, `events`, `notes`, `items`, `spending`, `subscriptions`, `files`, `spaces`, `invitations`, `share-links`, `google`, `realtime`, `jobs`, `search`, `inbox` and others, under `app/server/src`. Pages and boards are stored as items, which is what lets spaces, trash and links work across them.

## Data

- **PostgreSQL** holds everything durable, through Prisma. The schema is `app/server/prisma/schema.prisma`, with migrations in `app/server/prisma/migrations`.
- **Redis** holds rate limits, sign-in attempt counters and caches.
- **Files volume** holds uploads, mounted at `/data/files` in production.

## Live co-editing

Pages are Yjs documents. The server exposes a WebSocket endpoint through the `realtime` module, applies updates to the stored document state and keeps a version history that can be restored.

Back to the [docs home](README.md).
