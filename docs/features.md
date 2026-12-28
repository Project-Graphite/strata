# Features

Overview of every area in Strata. All areas appear in the sidebar and can be reordered or hidden in Settings.

## Home

A customisable widget dashboard stored per account (`/me/dashboards`). The top row highlights upcoming items, due or overdue tasks, today's safe-to-spend amount and anything needing attention. Additional widgets include clock, renewals and spending, today's summary, agenda, weather and news.

## Tasks

A task has a title, due date, optional due time and time zone, priority, repeat rule, reminder, assignee, status and description.

- Status is `open`, `in_progress` or `done`.
- Tasks belong to epics, which can be shown as a list or as a board with columns.
- Tasks can have subtasks, comments with reactions, attachments and activity history.
- A task can be completed, reopened, moved and shared.
- Repeat rules are at most 300 characters.

## Agenda

Day, Week, Month and List views. Events have a start and end date, optional times and time zone, a repeat rule with excluded dates, a location, a meeting link, a description and a reminder. The agenda also shows due tasks and subscription renewals.

- Guests are invited by email and answer through an RSVP link. At most 50 guest invitations are sent per user per day.
- An event can carry a date poll: guests vote on options and the owner picks one.
- Calendars can be added by address and refreshed. The account has a private calendar feed (iCalendar) that can be reset or disabled.
- Google Calendar sync is optional and needs the `GOOGLE_*` variables. See [Configuration](configuration.md).

## Pages and Boards

- **Pages** are rich-text documents. They support live co-editing, comments (with a resolved state), version history with restore, properties and an optional database view. The document size limit is 5 MB.
- **Boards** are Excalidraw whiteboards. A board can be embedded in a page and has a thumbnail.
- Page access can be granted per person with the roles `view`, `comment`, `edit` and `manage`.
- Unsaved page drafts can be recovered.

## Spending

- **Overview**: monthly summary (spent, remaining, daily safe-to-spend and upcoming bills), bank messages to confirm, category budgets, account balances and recent transactions.
- **Transactions** lists and filters everything by account, card, category, amount and date.
- **Accounts** holds net worth, accounts with their cards, what you owe, savings goals and things you own.
- **Recurring** holds subscriptions and instalments.
- **Insights** compares months, categories and merchants.
- Transactions can be exported as CSV and imported from a file (with a check step before import). Deleted transactions go to a trash and can be restored.
- `GET /api/v1/exchange-rates` lists the available currencies.
- **Captures**: the Android app sends bank texts and payment notifications to `POST /api/v1/me/captures`. Purchases from known accounts are recorded automatically; others wait under “To confirm” to be saved or ignored. Choosing an account on a pending capture saves it and remembers the sender for future messages. Sender and merchant rules automate recurring patterns.
- A forwarding app can send messages instead, with a token that holds the `spending:capture` scope.

## Android app

A native Kotlin and Compose app in `android/`, installed from the `strata.apk` asset of a GitHub release.

- Caches data on the device so it works offline.
- Queues offline edits and syncs them in order once reconnected.
- Sends push notifications for the alerts enabled on the device.
- Captures bank texts and payment notifications for Spending.
- Updates automatically from GitHub releases.

## Subscriptions

Recurring subscriptions with price history, a summary of next renewals and the monthly total. A subscription can be marked as used, cancelled and resumed. In the Android app, each subscription opens on its own page with its price, next renewal, reminder and price history.

## Files

- An upload library with folders, rename, move, trash and restore, and a storage view.
- Uploads accept images, PDFs, plain text, Office documents and zip files, up to 25 MB per file.
- Each account has a storage quota (`fileQuotaMb`, 150 MB by default). See [Configuration](configuration.md).
- Google Drive import needs `GOOGLE_API_KEY` and `GOOGLE_APP_ID`.

## Bookmarks

Links saved to read later. Strata fetches a preview and the article text, and you can refresh them at any time.

## Journal and Habits

- **Journal** has a page and a mood for each day.
- **Habits** tracks daily check-ins and streaks. Habits can be attached to goals.

## Goals, People, Recipes

- **Goals** group habits.
- **People** stores contacts.
- **Recipes** can be imported from a web page, planned in a weekly meal plan and turned into a shopping list.

## Tidy

Rules match items by title, item kind or file type to apply tags automatically. Scan, preview and apply changes in batches, with full undo support in history. Supported actions are `archive`, `trash` and `tag`.

## Weekly review

`POST /api/v1/me/weekly-review` creates a weekly review page. The route is limited to 20 requests per hour.

## Spaces

A Space is a shared area. Members have the role `owner`, `editor` or `viewer`. Spaces support invitations, member management, archiving, ownership transfer, settings, storage figures and an activity feed. Pages, tasks and boards are placed in a Space.

- **Share links** give access to an item with `view` or `edit` access, an optional expiry and an optional slug, and can be revoked.
- **Watchers** notify a user of changes to an item.
- **Webhooks** deliver Space activity to an HTTPS address. See [Account and security](reference/api-account.md#webhooks).

## Search

`GET /api/v1/search` searches items. The route is limited to 600 requests per hour.

## Account

- Registration with email verification, optional invitation code, and Google sign-in.
- Two-step sign-in with an authenticator code and recovery codes.
- A list of devices and sessions that can be revoked.
- Personal access tokens with scopes for the HTTP API. See [Reference](reference/README.md).
- Audit log of account events, an inbox of notifications, web push, data export and account deletion.
- Passwords are 12 to 128 characters. Handles are 3 to 32 characters.

## Administration

Users with the `admin` or `system_manager` role can list users and change site settings. The role is granted from the command line. See [Development](development.md#commands).
