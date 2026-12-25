# Strata

Strata is a free, open source personal workspace for tasks, agenda, pages, whiteboards, spending, subscriptions and files, available as a web app, a PWA and an Android app.

## Capabilities

- Tasks with epics, boards, repeat rules, comments and attachments.
- An agenda with Day, Week, Month and List views, guests with RSVPs, date polls and Google Calendar sync.
- Pages with live co-editing, comments and version history, and Excalidraw boards.
- Spending: accounts, cards, transactions, budgets, instalments, savings goals, net worth and recurring subscriptions.
- A file library with folders, trash, storage quota and Google Drive import.
- Spaces for sharing pages, tasks and boards with members, invitations and share links.
- Bookmarks, journal, habits, goals, people and recipes.
- Accounts with two-step sign-in, a device list, data export and personal access tokens for the HTTP API.

## At a glance

| Item | Value |
| :--- | :--- |
| Platform | Web, PWA and Android (native Kotlin) |
| Server | NestJS (Node.js), Prisma |
| Frontend | React, Vite |
| Storage | PostgreSQL, Redis, a files volume |
| Licence | MIT |
| Status | Released. See the [latest release](https://github.com/Project-Graphite/strata/releases/latest) |
| Live address | [strata.project-graphite.com](https://strata.project-graphite.com) |
| Source | [github.com/Project-Graphite/strata](https://github.com/Project-Graphite/strata) |

## Documentation

- [Installation](installation.md): requirements, the local Docker stack, verification, update and removal.
- [Configuration](configuration.md): every environment variable, site settings and where files live.
- [Features](features.md): what each area of the app does, with its limits.
- [Architecture](architecture.md): components, data flow and storage.
- [Reference](reference/README.md): conventions of the HTTP API, authentication, scopes and rate limits.
  - [Account and security](reference/api-account.md): sign-in, profile, sessions, two-step, tokens, webhooks and notifications.
  - [Spaces and items](reference/api-spaces-items.md): spaces, invitations, items, tags, share links and search.
  - [Tasks, agenda and pages](reference/api-tasks-agenda-pages.md): tasks, events, calendars, pages, comments, habits, journal and related areas.
  - [Spending and subscriptions](reference/api-spending.md): accounts, expenses, budgets, captures, goals, net worth and subscriptions.
  - [Files, integrations and operations](reference/api-files-operations.md): files, drive, Google, live updates, health and metrics.
  - [Data model](reference/data-model.md): the entities stored in PostgreSQL.
- [Deployment](deployment.md): the production image, ports, volumes, health endpoints and releases.
- [Development](development.md): repository layout, commands, tests and CI checks.
- [Troubleshooting](troubleshooting.md): symptoms, causes and resolutions.
