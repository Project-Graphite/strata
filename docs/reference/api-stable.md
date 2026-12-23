# Stable API for companion apps

[Lattice](https://github.com/Project-Graphite/lattice) and [Slate](https://github.com/Project-Graphite/slate) run on other machines and read a Strata server with a personal access token. Their users update them and their server at different times, so the routes and fields on this page are promised to stay. Everything else in the [API reference](README.md) may change in any release.

All routes are under `/api/v1`, take `Authorization: Bearer strata_pat_…` and speak JSON. `app/server/test/integration/stable-api.spec.ts` calls them and fails when one changes shape.

## What may change

Without notice:

- A new route, a new optional query parameter or a new optional body field.
- A new field in a reply.
- A new value of `kind` in search results, agenda entries or page lists. Clients skip values they do not know.
- The wording of an error `message`.

Only with notice:

- Removing or renaming a route, a field or a value listed here.
- Changing the type of a field, or letting a field that always has a value be `null`.
- Making an optional body field or query parameter required, or refusing a value that was accepted.
- Needing a different scope, or answering a different status for the cases in [Errors](#errors).

## How a change is announced

A change that needs notice is listed under [Announced changes](#announced-changes) and in the release notes of the release that announces it. The old route or field keeps working for at least 90 days after that release, next to its replacement. A security fix may cut this short; its release notes say so.

### Announced changes

None.

## Scopes

`items:read` for every `GET` below, `items:write` for everything that changes something, and `spaces:read` for `GET /spaces`. `POST /me/calendars/refresh` needs only `items:read`.

## Errors

A refusal answers with a JSON body whose `message` is a string or a list of strings.

| Status | Meaning |
| :--- | :--- |
| `401` | The token is unknown, expired or revoked. |
| `403` | The token lacks the scope. |
| `404` | No such thing, or it is not yours. |

`PATCH /tasks/00000000-0000-0000-0000-000000000000` with `{}` is used to learn whether a token can write: it answers `403` for a read-only token and neither `401` nor `403` for one with `items:write`.

## Pages

A note is `{ id, slug, title, quick, pinnedAt, updatedAt, trashedAt }`. `pinnedAt` and `trashedAt` are `null` or a time.

| Route | Sends | Fields used in the reply |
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

| Route | Sends | Fields used in the reply |
| :--- | :--- | :--- |
| `GET /me/tasks?page=` | | `{ results: [task], totalPages }` |
| `GET /tasks/today` | | A list of tasks. |
| `GET /tasks/:id` | | The task. |
| `POST /me/tasks` | `{ title, dueDate?, dueTime? }` | `{ id }` |
| `PATCH /tasks/:id` | `{ title }`, or `{ dueDate, dueTime }` where `null` clears | |
| `POST /tasks/:id/complete`, `POST /tasks/:id/reopen` | | |

## Events and the agenda

An agenda entry has `kind`, `title`, `allDay`, `start`, `end`, `location` and `itemId`. `start` is a date for an all-day entry and a time otherwise; `end` and `location` may be `null`. An entry of kind `external` comes from a followed calendar and also has `calendarId` and `uid`.

An event is `{ title, description, location, meetingUrl, startsOn, startTime, endsOn, endTime, timeZone, repeatRule, guests: [{ id, name, response }] }`. A guest who has not answered has the response `pending`.

| Route | Sends | Fields used in the reply |
| :--- | :--- | :--- |
| `GET /agenda?from=&to=` | | A list of entries. |
| `POST /me/events` | `{ title, startsOn, endsOn, startTime, endTime, location, meetingUrl, description, repeatRule, timeZone }` | `{ id }` |
| `PATCH /events/:id` | Any of the fields above | `{ id }` |
| `GET /events/:id` | | The event. |
| `POST /events/:id/guests` | `{ name, email? }` | `{ guest: { id }, emailed }` |
| `DELETE /events/:id/guests/:guestId` | | |

## Calendars

| Route | Sends | Fields used in the reply |
| :--- | :--- | :--- |
| `GET /me/calendars` | | `[{ id, name, lastError }]` |
| `POST /me/calendars/refresh` | | |
| `GET /calendars/:id/event?uid=` | | The event fields above that a followed calendar has. |
| `GET /me/google/calendars` | | `{ calendars: [{ id, name, color, isDefault, synced, writable }] }` |
| `POST /me/google/calendars/:id/default` | | |

## Habits

| Route | Sends | Fields used in the reply |
| :--- | :--- | :--- |
| `GET /me/habits` | | `[{ id, name, perWeek, recent }]`, where `recent` lists the checked days of the last seven as `yyyy-mm-dd`. |
| `POST /me/habits` | `{ name, perWeek }` | `{ id }` |
| `PATCH /habits/:id` | `{ name, perWeek }` | |
| `DELETE /habits/:id` | | |
| `PUT /habits/:id/check-ins/:day`, `DELETE /habits/:id/check-ins/:day` | | |

## Web addresses

The companion apps also open these pages in a browser, and they are kept on the same terms: `/tasks?task=:id`, `/pages/:slug`, `/boards/:slug`, `/events/:id` and `/settings/developer`.
