<p align="center"><img src=".images/icon.png" width="96" alt="Strata"></p>

<h1 align="center">Strata</h1>

<p align="center">Your tasks, calendar, notes, whiteboards, spending and files in one place.<br>On the web and on Android, free and open source.</p>

<p align="center">
  <img src=".images/tour.webp" width="900" alt="A short tour of Strata: the home page, the calendar and a page on the web, while on the phone a task is ticked off and a bank text arrives and turns into an expense">
</p>

I built Strata because my life was spread across Notion and a handful of other apps, and none of them knew what the
others were up to. Now the same calendar has the dentist, the invoice I still have to send and the subscription
that renews that day.

| ![Two phones: a text from a bank arrives and the payment is already at the top of the list, and the Money page with what is safe to spend a day](.images/bank.png) | ![A whiteboard called Where does the sofa go, with a room, furniture and sticky notes](.images/board.png) |
| --- | --- |
| A bank text comes in, and the Android app writes the expense down. That's the part I wanted most. | A board, for whatever won't fit in a list. |

Use it at [strata.project-graphite.com](https://strata.project-graphite.com) or
[run it on your own server](docs/installation.md#host-it-yourself). How it got here, including the version I didn't
like opening, is on [project-graphite.com/strata](https://project-graphite.com/strata). The person, the sofa and the
bank in the pictures are made up.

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
