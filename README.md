![Strata landing page](.images/landing.png)

# Strata

A free, open source personal workspace for your tasks, agenda, notes, whiteboards, spending and files. Live at [strata.project-graphite.com](https://strata.project-graphite.com).

## What it does

- **Home, Tasks and Agenda**: widget dashboards, task lists and boards, and Day, Week, Month and List calendars with RSVPs and Google Calendar sync.
- **Pages and Boards**: notes with live co-editing and version history, and Excalidraw whiteboards you can embed in pages.
- **Spending**: accounts, budgets, recurring subscriptions and net worth. The Android app captures bank texts and payment notifications.
- **Android app**: native Kotlin and Compose, works offline and updates itself from GitHub releases.
- **Files, Bookmarks, Journal and Habits**: an upload library, a read-later list, a daily journal and streaks.
- **Spaces**: share pages, tasks and boards with members, invitations and share links.
- **Accounts**: two-step sign-in, device list, data export and account deletion.

## How it works

```mermaid
flowchart LR
    Browser["Web app (React) / Android app (Kotlin)"] --> API["NestJS server<br/>/api/v1 + built frontend"]
    API --> PG[(PostgreSQL)]
    API --> Redis[(Redis)]
    API --> Files[("Files volume")]
```

One container serves the built React frontend and the `/api/v1` API, and runs Prisma migrations when it starts. PostgreSQL holds the data, Redis holds rate limits and caches, and uploads live on a volume.

## Run it

```sh
docker compose up -d --build
```

| Address | What it is |
| :--- | :--- |
| http://localhost:4104 | the app, through Vite |
| http://localhost:4102 | the server directly |
| http://localhost:4125 | Mailpit, which catches every email sent locally |

Checks run from `app/`:

```sh
npm ci && npm run lint && npm test && npm run build
```

## Project layout

| Folder | What it is |
| :--- | :--- |
| `app/server` | NestJS API, Prisma schema and migrations |
| `app/frontend` | React app |
| `app/frontend/src/app` | app shell, routes and the outage gate |
| `app/frontend/src/modules` | one folder per feature, with its pages, components and data |
| `app/frontend/src/shared` | API client, session, navigation and components used across features |
| `app/frontend/src/ui` | the UI kit |
| `android` | native Android app (Kotlin and Compose) |
| `compose.yaml` | local development stack |

Part of [Project Graphite](https://project-graphite.com).
