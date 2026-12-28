# Stable API for companion apps

[Lattice](https://github.com/Project-Graphite/lattice) and [Slate](https://github.com/Project-Graphite/slate) connect to Strata using a personal access token. Because companion apps and servers are updated on different schedules, the routes and fields on this page are kept stable across releases. Other routes in the [API reference](README.md) may change between releases.

All routes are under `/api/v1`, accept `Authorization: Bearer strata_pat_…` and use JSON. `app/server/test/integration/stable-api.spec.ts` verifies their response shapes in CI.

## What may change

Without notice:

- A new route, a new optional query parameter or a new optional body field.
- A new field in a response.
- A new value of `kind` in search results, agenda entries or page lists. Clients skip values they do not know.
- The wording of an error `message`.

Only with notice:

- Removing or renaming a route, a field or a value listed here.
- Changing the type of a field, or letting a field that always has a value be `null`.
- Making an optional body field or query parameter required, or refusing a value that was accepted.
- Requiring a different scope, or returning a different status code for the cases in [Errors](#errors).

## How a change is announced

A change that needs notice is listed under [Announced changes](#announced-changes) and in the release notes of the release that announces it. The old route or field keeps working for at least 90 days after that release, next to its replacement. A security fix may cut this short; its release notes say so.

### Announced changes

None.

## Scopes

`items:read` for all `GET` routes below, `items:write` for write routes (`POST`, `PUT`, `PATCH`, `DELETE`), and `spaces:read` for `GET /spaces`. `POST /me/calendars/refresh` requires only `items:read`.

## Errors

Error responses return a JSON body with `message` as a string or array of strings.

| Status | Meaning |
| :--- | :--- |
| `401` | The token is invalid, expired or revoked. |
| `403` | The token lacks the required scope. |
| `404` | Resource not found, or not accessible to this account. |

Send `PATCH /tasks/00000000-0000-0000-0000-000000000000` with `{}` to check whether a token has write access: read-only tokens return `403`, while tokens with `items:write` return neither `401` nor `403`.

## Pages

A note is `{ id, slug, title, quick, pinnedAt, updatedAt, trashedAt }`. `pinnedAt` and `trashedAt` are `null` or a timestamp.

| Route | Input | Response fields |
| :--- | :--- | :--- |
| `GET /me/notes?kind=quick` | | A list of notes (`trashedAt` not included). |
| `POST /me/notes` | `{ title, text, quick: true }` or `{ title }` | The note. `text` is at most 10,000 characters, `title` 200. |
| `GET /notes/:id` | | The note. |
| `GET /notes/:id/content` | | `{ text }` |
| `PUT /notes/:id/content` | `{ text }` | |
| `PATCH /notes/:id` | `{ title, expectedTitle }`, `expectedTitle` optional | |
| `GET /me/page-children`, `GET /spaces/:spaceId/page-children` | `?parentId=`, `?cursor=` | `{ pages: [{ id, slug, title, kind, quick, hasChildren, spaceName }], nextCursor }`. `spaceName` may be absent. |
| `GET /spaces` | | `[{ id, name, archived }]` |
| `GET /search?q=` | | `{ items: [{ id, slug, title, kind }] }`, with `kind` among `note`, `board`, `task` and others. |
| `GET /items/:id` | | `{ title, trashedAt }` |
| `POST /items/:id/trash` | | |

`PUT /notes/:id/content` compares the text with the page line by line. Lines that stay keep their formatting, and images, tables and empty lines stay in place.

## Tasks

A task is `{ id, title, status, dueDate, dueTime, completedAt }`. `status` is `done` once finished. `dueDate` is `yyyy-mm-dd`, `dueTime` is `hh:mm`, and both may be `null`.

| Route | Input | Response fields |
| :--- | :--- | :--- |
| `GET /me/tasks?page=` | | `{ results: [task], totalPages }` |
| `GET /tasks/today` | | A list of tasks. |
| `GET /tasks/:id` | | The task. |
| `POST /me/tasks` | `{ title, dueDate?, dueTime? }` | `{ id }` |
| `PATCH /tasks/:id` | `{ title }`, or `{ dueDate, dueTime }` where `null` clears | |
| `POST /tasks/:id/complete`, `POST /tasks/:id/reopen` | | |

## Events and the agenda

An agenda entry has `kind`, `title`, `allDay`, `start`, `end`, `location` and `itemId`. `start` is a date for an all-day entry and a time otherwise; `end` and `location` may be `null`. An entry of kind `external` comes from a followed calendar and also has `calendarId` and `uid`.

An event is `{ title, description, location, meetingUrl, startsOn, startTime, endsOn, endTime, timeZone, repeatRule, guests: [{ id, name, response }] }`. A guest who has not responded has the response `pending`.

| Route | Input | Response fields |
| :--- | :--- | :--- |
| `GET /agenda?from=&to=` | | A list of entries. |
| `POST /me/events` | `{ title, startsOn, endsOn, startTime, endTime, location, meetingUrl, description, repeatRule, timeZone }` | `{ id }` |
| `PATCH /events/:id` | Any of the fields above | `{ id }` |
| `GET /events/:id` | | The event. |
| `POST /events/:id/guests` | `{ name, email? }` | `{ guest: { id }, emailed }` |
| `DELETE /events/:id/guests/:guestId` | | |

## Calendars

| Route | Input | Response fields |
| :--- | :--- | :--- |
| `GET /me/calendars` | | `[{ id, name, lastError }]` |
| `POST /me/calendars/refresh` | | |
| `GET /calendars/:id/event?uid=` | | The event fields above that a followed calendar has. |
| `GET /me/google/calendars` | | `{ calendars: [{ id, name, color, isDefault, synced, writable }] }` |
| `POST /me/google/calendars/:id/default` | | |

## Habits

| Route | Input | Response fields |
| :--- | :--- | :--- |
| `GET /me/habits` | | `[{ id, name, perWeek, recent }]`, where `recent` lists the checked days of the last seven as `yyyy-mm-dd`. |
| `POST /me/habits` | `{ name, perWeek }` | `{ id }` |
| `PATCH /habits/:id` | `{ name, perWeek }` | |
| `DELETE /habits/:id` | | |
| `PUT /habits/:id/check-ins/:day`, `DELETE /habits/:id/check-ins/:day` | | |

## Web addresses

Companion apps also open these browser routes under the same stability guarantee: `/tasks?task=:id`, `/pages/:slug`, `/boards/:slug`, `/events/:id` and `/settings/developer`.
