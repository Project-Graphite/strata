# Features

This page describes each area of Strata, its behaviour and its limits. The sidebar lists every area, and areas can be reordered and hidden in Settings.

## Home

A dashboard of widgets. The top row shows what is next, what is due or overdue, the safe-to-spend figure for today and anything that needs attention. Further widgets include the clock, renewals and spend, today, the agenda, weather and news. Dashboards are stored per account (`/me/dashboards`).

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

- **Overview** shows the month: spent, left to spend, what is safe to spend a day and what is still to pay, then bank messages to confirm, spending by category with its budgets, account balances and the latest transactions.
- **Transactions** lists and filters everything by account, card, category, amount and date.
- **Accounts** holds net worth, accounts with their cards, what you owe, savings goals and things you own.
- **Recurring** holds subscriptions and instalments.
- **Insights** compares months, categories and merchants.
- Transactions can be exported as CSV and imported from a file (with a check step before import). Deleted transactions go to a trash and can be restored.
- `GET /api/v1/exchange-rates` lists the available currencies.
- **Captures**: the Android app sends bank texts and payment notifications to `POST /api/v1/me/captures`. A purchase is recorded without asking once its account is known. The others wait under “To confirm”, where they can be saved all at once, one by one, or ignored. When only the account is missing, choosing it on the card saves the purchase and is remembered. Sender rules and merchant rules automate repeats.
- A forwarding app can send messages instead, with a token that holds the `spending:capture` scope.

## Android app

A native Kotlin and Compose app in `android/`, installed from the `strata.apk` asset of a GitHub release.

- What has been read is kept on the phone, so it opens without a network.
- Changes made offline wait in an outbox and are sent in order.
- It shows push notifications for the notices chosen for the device.
- It captures bank texts and payment notifications for Spending.
- It updates itself from GitHub releases.

## Subscriptions

Recurring subscriptions with price history, a summary of next renewals and the monthly total. A subscription can be marked as used, cancelled and resumed. In the Android app, each subscription opens on its own page with its price, next renewal, reminder and price history.

## Files

- An upload library with folders, rename, move, trash and restore, and a storage view.
- Uploads accept images, PDFs, plain text, Office documents and zip files, up to 25 MB per file.
- Each account has a storage quota (`fileQuotaMb`, 150 MB by default). See [Configuration](configuration.md).
- Google Drive import needs `GOOGLE_API_KEY` and `GOOGLE_APP_ID`.

## Bookmarks

Links saved to read later. Strata fetches a preview and the article text, and the fetch can be repeated.

## Journal and Habits

- **Journal** has a page and a mood for each day.
- **Habits** tracks daily check-ins and streaks. Habits can be attached to goals.

## Goals, People, Recipes

- **Goals** group habits.
- **People** stores contacts.
- **Recipes** can be imported from a web page, planned in a weekly meal plan and turned into a shopping list.

## Tidy

Rules match items by title text, item kind or file type and attach a tag. A scan, a preview and an apply step produce batches, and the history of batches can be undone. The recorded actions are `archive`, `trash` and `tag`.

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
