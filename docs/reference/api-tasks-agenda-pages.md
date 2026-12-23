# Tasks, agenda and pages

This page lists the HTTP routes for tasks, events, calendars, pages, comments, habits, journal, goals, bookmarks, people, recipes and the weekly review.

Paths are relative to `/api/v1`. See [Reference](README.md) for the Auth column and rate limits.

## Tasks

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/spaces/:spaceId/lists` | `items:read` | List the task lists of a Space. |
| POST | `/spaces/:spaceId/lists` | `items:write` | Create a task list in a Space. |
| GET | `/me/lists` | `items:read` | List personal task lists. |
| POST | `/me/lists` | `items:write` | Create a personal task list. |
| PUT | `/lists/:id/view` | `items:write` | Set the view of a list. |
| GET | `/spaces/:spaceId/tasks` | `items:read` | List the tasks of a Space. |
| POST | `/spaces/:spaceId/tasks` | `items:write` | Create a task in a Space. |
| GET | `/me/tasks` | `items:read` | List personal tasks. |
| POST | `/me/tasks` | `items:write` | Create a personal task. |
| GET | `/me/task-filters` | `items:read` | Task filters of the user. |
| GET | `/tasks/today` | `items:read` | Tasks due today. |
| GET | `/tasks/:id` | `items:read` | Read a task. |
| PATCH | `/tasks/:id` | `items:write` | Update a task. |
| POST | `/tasks/:id/complete` | `items:write` | Complete a task. |
| POST | `/tasks/:id/reopen` | `items:write` | Reopen a task. |
| POST | `/tasks/:id/move` | `items:write` | Move a task. |
| GET | `/tasks/:id/activity` | `items:read` | Activity of a task. |
| POST | `/tasks/:id/share` | `items:write` | Share a task. Limit 200 per day. |
| GET | `/spaces/:spaceId/task-columns` | `items:read` | List board columns of a Space. |
| POST | `/spaces/:spaceId/task-columns` | `items:write` | Create a board column in a Space. |
| GET | `/me/task-columns` | `items:read` | List personal board columns. |
| POST | `/me/task-columns` | `items:write` | Create a personal board column. |
| PATCH | `/task-columns/:id` | `items:write` | Rename a column. |
| DELETE | `/task-columns/:id` | `items:write` | Delete a column. |

### Task comments and attachments

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/tasks/:id/comments` | `items:read` | List comments. |
| POST | `/tasks/:id/comments` | `items:write` | Add a comment. Limit 120 per hour. |
| PATCH | `/tasks/:id/comments/:commentId` | `items:write` | Edit a comment. |
| DELETE | `/tasks/:id/comments/:commentId` | `items:write` | Delete a comment. |
| PUT | `/tasks/:id/comments/:commentId/reactions/:emoji` | `items:write` | Add a reaction. Limit 600 per hour. |
| DELETE | `/tasks/:id/comments/:commentId/reactions/:emoji` | `items:write` | Remove a reaction. |
| GET | `/tasks/:id/attachments` | `items:read` | List attachments. |
| POST | `/tasks/:id/attachments` | `items:write` | Upload an attachment. Limit 200 per day. |
| PUT | `/tasks/:id/attachments/:fileId` | `items:write` | Attach an existing file. |
| DELETE | `/tasks/:id/attachments/:fileId` | `items:write` | Detach a file. |

## Events and agenda

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| POST | `/me/events` | `items:write` | Create an event. |
| GET | `/agenda` | `items:read` | Events, due tasks and renewals for a date range. |
| GET | `/events/:id` | `items:read` | Read an event. |
| PATCH | `/events/:id` | `items:write` | Update an event. |
| POST | `/events/:id/guests` | `items:write` | Invite a guest. Limit 50 per day. |
| DELETE | `/events/:id/guests/:guestId` | `items:write` | Remove a guest. |
| GET | `/rsvp/:code` | Public | Open an RSVP link. Limit 120 per hour. |
| POST | `/rsvp/:code` | Public | Answer an RSVP. Limit 30 per hour. |
| GET | `/events/:id/poll` | `items:read` | Read the date poll of an event. |
| PUT | `/events/:id/poll` | `items:write` | Create or change the date poll. |
| DELETE | `/events/:id/poll` | `items:write` | Close the date poll. |
| PUT | `/events/:id/poll/votes` | `items:write` | Vote on poll options. |
| POST | `/events/:id/poll/pick` | `items:write` | Pick the winning option. |
| GET | `/rsvp/:code/poll` | Public | A guest's view of the poll. Limit 120 per hour. |
| PUT | `/rsvp/:code/poll` | Public | A guest's vote. Limit 30 per hour. |

## Calendars

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/calendar-feed` | Session | Status of the private calendar feed. |
| POST | `/me/calendar-feed` | Session | Create or reset the feed address. Limit 20 per hour. |
| DELETE | `/me/calendar-feed` | Session | Disable the feed. |
| GET | `/calendar/:file` | Public | The iCalendar feed. Limit 120 per hour. |
| GET | `/me/calendars` | `items:read` | List subscribed calendars. |
| POST | `/me/calendars` | `items:write` | Subscribe to a calendar. Limit 20 per hour. |
| POST | `/me/calendars/refresh` | `items:read` | Refresh every calendar. Limit 600 per hour. |
| GET | `/calendars/:id/event` | `items:read` | Read an event of a subscribed calendar. |
| POST | `/calendars/:id/refresh` | `items:write` | Refresh one calendar. Limit 30 per hour. |
| DELETE | `/calendars/:id` | `items:write` | Remove a calendar. |

## Pages and boards

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/pages` | `items:read` | List personal pages. |
| GET | `/me/notes` | `items:read` | List pages from every Space and personal pages. With `kind=quick`, each note has a `preview` of its first 200 characters. |
| POST | `/me/notes` | `items:write` | Create a personal page. |
| GET | `/me/page-children` | `items:read` | Child pages of a personal page. |
| POST | `/me/page-drafts` | `items:write` | Recover a personal page draft. Limit 200 per day. |
| GET | `/me/drafts` | `items:read` | List drafts. |
| GET | `/spaces/:spaceId/notes` | `items:read` | List the pages of a Space. |
| POST | `/spaces/:spaceId/notes` | `items:write` | Create a page in a Space. |
| GET | `/spaces/:spaceId/page-children` | `items:read` | Child pages in a Space. |
| POST | `/spaces/:spaceId/page-drafts` | `items:write` | Recover a page draft in a Space. Limit 200 per day. |
| GET | `/notes/:id` | `items:read` | Read a page. |
| PATCH | `/notes/:id` | `items:write` | Update a page. |
| GET | `/notes/:id/content` | `items:read` | Read the page content. |
| PUT | `/notes/:id/content` | `items:write` | Write the page content, see [Page text](#page-text). |
| GET | `/notes/:id/document` | `items:read` | Read the page as blocks. |
| PATCH | `/notes/:id/document` | `items:write` | Change blocks of the page. |
| GET | `/notes/:id/board` | `items:read` | Read a board. |
| GET | `/notes/:id/board/thumbnail` | `items:read` | Board thumbnail. |
| GET | `/notes/:id/versions` | `items:read` | List versions. |
| GET | `/notes/:id/versions/:versionId` | `items:read` | Read a version. |
| POST | `/notes/:id/versions/:versionId/restore` | `items:write` | Restore a version. |
| GET | `/notes/:id/database` | `items:read` | Read the database view of a page. |
| PUT | `/notes/:id/database` | `items:write` | Save the database view. |
| DELETE | `/notes/:id/database` | `items:write` | Remove the database view. |
| PATCH | `/notes/:id/properties` | `items:write` | Set page properties. |
| GET | `/notes/:id/people` | `items:read` | List people with access to a page. |
| PUT | `/notes/:id/people` | `items:write` | Grant a role (`view`, `comment`, `edit`, `manage`). |
| DELETE | `/notes/:id/people/:userId` | `items:write` | Remove a person's access. |
| GET | `/notes/:id/files/:fileId` | `items:read` | Download a file used by a page. |
| GET | `/notes/:id/comments` | `items:read` | List comments. |
| POST | `/notes/:id/comments` | `items:write` | Add a comment. Limit 120 per hour. |
| PATCH | `/comments/:id` | `items:write` | Edit a comment. |
| DELETE | `/comments/:id` | `items:write` | Delete a comment. |
| PUT | `/comments/:id/resolved` | `items:write` | Mark a comment resolved. |
| DELETE | `/comments/:id/resolved` | `items:write` | Reopen a comment. |

### Page text

`PUT /notes/:id/content` takes `{"text"}` or `{"blocks"}`.

- `text` is compared with the page line by line. Lines that stay keep their formatting, and what `GET /notes/:id/content` does not show, such as images, tables and empty lines, stays in place. A line added after a list item, or right above a list, joins the list.
- `blocks` replaces the whole page. Each block is `["heading" | "paragraph", text]` or `["bullets" | "numbers" | "tasks", [lines]]`.

### Page blocks

`GET /notes/:id/document` returns `{"revision", "blocks"}`. A block is `{"type", "attrs", "content", "text", "marks"}`, the JSON the web editor uses, and `revision` changes when the page does. Boards return `400`.

`PATCH /notes/:id/document` takes `{"ops": []}` with 1 to 200 operations. They are applied together to the live page, so open editors see them, and the answer has the same shape as the read.

| Operation | Effect |
| :--- | :--- |
| `{"op": "set", "id", "node"}` | Replaces the type, attributes and content of a block at any depth and keeps its `id`. Text is edited in place. |
| `{"op": "insert", "parent", "after", "node"}` | Adds a block after `after`, or first when `after` is `null`. `parent` is optional. |
| `{"op": "move", "id", "parent", "after"}` | Moves a block. |
| `{"op": "delete", "id"}` | Removes a block. A list or list item left empty goes with it. |

An unknown block, or an inserted `id` the page already has, returns `409` `This page changed. Reload it and try again.` and nothing is applied. A block placed where it cannot go, such as a paragraph directly in a list, returns `400`.

## Habits, goals and journal

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/habits` | `items:read` | List habits. |
| POST | `/me/habits` | `items:write` | Create a habit. |
| PATCH | `/habits/:id` | `items:write` | Update a habit. |
| DELETE | `/habits/:id` | `items:write` | Delete a habit. |
| PUT | `/habits/:id/check-ins/:day` | `items:write` | Record a check-in for a day. |
| DELETE | `/habits/:id/check-ins/:day` | `items:write` | Undo a check-in. |
| GET | `/me/goals` | `items:read` | List goals. |
| POST | `/me/goals` | `items:write` | Create a goal. |
| GET | `/goals/:id` | `items:read` | Read a goal. |
| PATCH | `/goals/:id` | `items:write` | Update a goal. |
| PUT | `/goals/:id/habits` | `items:write` | Set the habits of a goal. |
| GET | `/me/journal` | `items:read` | Journal entries of a year. |
| GET | `/me/journal/:day` | `items:read` | Journal entry of a day. |
| POST | `/me/journal/:day/page` | `items:write` | Open the page of a day. |
| PUT | `/me/journal/:day/mood` | `items:write` | Set the mood of a day. |
| POST | `/me/weekly-review` | `items:write` | Create a weekly review page. Limit 20 per hour. |

## Bookmarks, people and recipes

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/bookmarks` | `items:read` | List bookmarks. |
| POST | `/me/bookmarks` | `items:write` | Save a bookmark. Limit 60 per hour. |
| POST | `/bookmarks/preview` | `items:read` | Fetch a preview of an address. Limit 60 per hour. |
| GET | `/bookmarks/:id` | `items:read` | Read a bookmark. |
| PATCH | `/bookmarks/:id` | `items:write` | Update a bookmark. |
| POST | `/bookmarks/:id/fetch` | `items:write` | Fetch the page again. Limit 60 per hour. |
| PUT | `/bookmarks/:id/article` | `items:write` | Save the article text. |
| GET | `/me/people` | `items:read` | List people. |
| POST | `/me/people` | `items:write` | Create a person. |
| GET | `/people/:id` | `items:read` | Read a person. |
| PATCH | `/people/:id` | `items:write` | Update a person. |
| GET | `/me/recipes` | `items:read` | List recipes. |
| POST | `/me/recipes` | `items:write` | Create a recipe. |
| POST | `/recipes/import` | `items:write` | Import a recipe from a web page. Limit 30 per 10 minutes. |
| GET | `/recipes/:id` | `items:read` | Read a recipe. |
| PATCH | `/recipes/:id` | `items:write` | Update a recipe. |
| GET | `/me/meal-plan` | `items:read` | The meal plan of a week. |
| POST | `/me/meal-plan` | `items:write` | Add a meal. |
| DELETE | `/meal-plan/:id` | `items:write` | Remove a meal. |
| POST | `/me/meal-plan/shopping-list` | `items:write` | Build a shopping list from the meal plan. |
