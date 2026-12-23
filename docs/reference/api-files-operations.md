# Files, integrations and operations

This page lists the HTTP routes for files, the drive, Google integrations, live updates, health checks and metrics.

Paths are relative to `/api/v1`. See [Reference](README.md) for the Auth column and rate limits.

## Files and drive

Uploads are limited to 25 MB per file and to the per-user quota (`fileQuotaMb`). The file name of `POST /me/files` is sent in the `x-file-name` header.

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| POST | `/me/files` | `items:write` | Upload a personal file. Limit 200 per day. |
| POST | `/spaces/:spaceId/files` | `items:write` | Upload a file to a Space. Limit 200 per day. |
| GET | `/files/:id` | `items:read` | Download a file. |
| GET | `/me/storage` | `items:read` | Storage used and quota. |
| GET | `/me/drive` | `items:read` | List the drive contents. |
| POST | `/me/folders` | `items:write` | Create a folder. |
| PATCH | `/me/drive/:id` | `items:write` | Rename a file or folder. |
| POST | `/me/drive/move` | `items:write` | Move files or folders. |
| POST | `/me/drive/trash` | `items:write` | Move files or folders to the trash. |
| POST | `/me/drive/restore` | `items:write` | Restore files or folders from the trash. |

## Google

These routes need the `GOOGLE_*` variables. See [Configuration](../configuration.md).

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/google` | Session | Status of the linked Google account. |
| DELETE | `/me/google` | Session | Unlink the Google account. Limit 10 per hour. |
| GET | `/me/google/picker` | Session | Settings for the Drive picker. Limit 60 per hour. |
| POST | `/me/google/drive` | `items:write` | Import files from Drive. Limit 60 per hour. |
| GET | `/me/google/calendars` | `items:read` | List Google calendars. |
| POST | `/me/google/calendars` | `items:write` | Add a Google calendar. Limit 30 per hour. |
| POST | `/me/google/calendars/sync` | `items:write` | Sync the Google calendars. Limit 30 per hour. |
| POST | `/me/google/calendars/:id/default` | `items:write` | Make a calendar the default. |
| DELETE | `/me/google/calendars/:id` | `items:write` | Remove a Google calendar. |

## Live updates

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/changes` | Session | Server-Sent Events stream of changes. Heartbeat every 25 seconds, closed after 15 minutes, 5 streams per user. Exceeding the stream limit returns `429`. |
| GET | `/me/changes/state` | Session | The topic counters. |
| WebSocket | `/realtime` | Session or share-link guest | Live co-editing of pages. |

The first event of the stream is `{"state": {"tasks": 12, "spending": 4}}`: how many changes each topic has had for this user. It is `{"state": null}` when Redis is unavailable. Later events carry `topic`, `spaceId` and `itemId` where they apply, and `version`, the new counter of that topic. Counters are dropped after 60 days without a change.

## Android app links

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/.well-known/assetlinks.json` | Public | The Android app id and release certificate. This path has no `/api/v1` prefix. |

## Health and metrics

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/health` | Public | Returns `{"status":"ok"}` while the process runs. |
| GET | `/ready` | Public | Returns `{"status":"ready"}` when PostgreSQL and Redis answer. Returns `503` with `Database is unavailable` or `Redis is unavailable` otherwise. |
| GET | `/metrics` | `Authorization: Bearer <METRICS_TOKEN>` | Prometheus metrics. Returns `404` when `METRICS_TOKEN` is not set and `401` when the token is wrong. |
