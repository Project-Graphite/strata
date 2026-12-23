# Reference

The reference documents the Strata HTTP API, its authentication, scopes, rate limits and conventions, and the pages that list every route and the data model.

## Pages

- [Account and security](api-account.md): sign-in, profile, sessions, two-step, tokens, webhooks, notifications, dashboards and administration.
- [Spaces and items](api-spaces-items.md): spaces, invitations, items, tags, share links, watchers, activity, search and tidy.
- [Tasks, agenda and pages](api-tasks-agenda-pages.md): tasks, events, calendars, pages, comments, habits, journal, goals, bookmarks, people and recipes.
- [Spending and subscriptions](api-spending.md): accounts, expenses, budgets, captures, savings goals, net worth and subscriptions.
- [Stable API for companion apps](api-stable.md): the routes that Lattice and Slate rely on, and how changes to them are announced.
- [Files, integrations and operations](api-files-operations.md): files, drive, avatars, Google, live updates, health and metrics.
- [Data model](data-model.md): the entities stored in PostgreSQL.

## Conventions

| Item | Value |
| :--- | :--- |
| Base path | `/api/v1`. Every path in the reference omits this prefix. |
| Format | JSON request and response bodies, except file uploads, the CSV export, the calendar feed and the metrics scrape. |
| Validation | Unknown body properties are rejected. Values are validated and converted. |
| Caching | Every `/api` response carries `Cache-Control: no-store`. |
| Identifiers | UUIDs. |
| Errors | `{ "statusCode": <number>, "message": <text>, "error": <text> }`. Unhandled errors return status `500` with a `requestId`. |
| No content | Routes that return nothing respond with `204`. |

In the route tables, `:name` marks a path parameter. The Auth column holds one of:

| Value | Meaning |
| :--- | :--- |
| `Public` | No authentication. |
| `Session` | A signed-in session. Personal access tokens receive `403`. |
| `Admin` | A signed-in session of an admin or system manager. |
| a scope | A session, or a personal access token that holds that scope. |

## Authentication

### Sessions

`POST /auth/login` signs a user in. If two-step sign-in is on, `POST /auth/two-step` completes it. The response contains an access token (a JWT valid for 15 minutes) and the server sets an HTTP-only `strata_refresh` cookie, scoped to `/api/v1/auth`, valid for 30 days. `POST /auth/refresh` exchanges the cookie for a new access token. Send the access token as:

```text
Authorization: Bearer <access token>
```

### Personal access tokens

Personal access tokens let scripts call the API. They are managed with the `/me/tokens` routes, which accept sessions only.

| Property | Value |
| :--- | :--- |
| Format | `strata_pat_` followed by a random string. Shown once, when created. |
| Header | `Authorization: Bearer strata_pat_...` |
| Name | 1 to 60 characters. |
| Lifetime | `expiresInDays` from 1 to 365. Default 90. |
| Limit | 20 active tokens per user. |
| Space | An optional `spaceId` restricts the token to one Space. A pinned token cannot reach personal items. |
| Creation | Requires the account password (and a two-step code when two-step sign-in is on). |

A token is refused with `403` on any route that has no scope in the tables, and with `403 This token needs the <scope> scope` when it lacks the scope the route requires.

### Scopes

| Scope | Covers |
| :--- | :--- |
| `account:read` | Profile, inbox, dashboards, home summary, widgets, avatars, the API reference. |
| `account:write` | Update the profile, dashboards, inbox read state and avatar. |
| `spaces:read` | List and read Spaces, members, invitations, activity and tags. |
| `spaces:write` | Create and change Spaces, members and invitations. |
| `items:read` | Read items: tasks, pages, events, files, spending, subscriptions and the rest. |
| `items:write` | Create, change and delete items. |
| `spending:capture` | Send bank message captures to `POST /me/captures`. |

`GET /me/api-reference` (scope `account:read`) returns the routes grouped by scope, generated from the running server.

## Rate limits

`RateLimitGuard` counts requests per user (per client IP for public routes) in Redis, with an in-memory counter alongside. When a limit is exceeded the server returns `429` with a `Retry-After` header in seconds.

- A route listed with a limit in the tables uses its own bucket. Routes that share a bucket name share the count.
- Any other route that does not read (not `GET`, `HEAD` or `OPTIONS`) is limited to 600 requests per 300 seconds.
- `GET` routes without a stated limit are not limited.
- `POST /auth/refresh` also limits each refresh cookie to 20 requests per 900 seconds.

## Repeating a request

A signed-in `POST` can carry an `Idempotency-Key` header of 8 to 100 letters, numbers, hyphens or underscores. Any other value returns `400`.

| Case | Answer |
| :--- | :--- |
| First request with the key on that path | Runs, and its status and body are kept for 24 hours. |
| Repeat after it finished | The same status and body, with `Idempotent-Replayed: true`. |
| Repeat while it is still running | `409` with `Retry-After: 1`. |

Answers of `429` and of `500` and above are not kept, and neither is the answer to a body that did not arrive in full. Without Redis every request runs.

## Live updates

| Interface | Path | Description |
| :--- | :--- | :--- |
| Server-Sent Events | `GET /me/changes` | Stream of changes for the signed-in user. Heartbeat every 25 seconds. Closes after 15 minutes. 5 streams per user. Session only. |
| JSON | `GET /me/changes/state` | The topic counters as JSON. Session only. |
| WebSocket | `/api/v1/realtime` | Live co-editing of pages (Hocuspocus, Yjs). |
