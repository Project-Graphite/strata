# Development

## Layout

| Folder | What it is |
| :--- | :--- |
| `app/server` | NestJS API, Prisma schema and migrations |
| `app/frontend` | React app and the Capacitor Android project |
| `compose.yaml` | local development stack |

`app/` is an npm workspace with the packages `server` and `frontend`.

## Run

```sh
docker compose up -d --build
```

See [Getting started](getting-started.md) for the addresses.

## Checks

Run these from `app/`:

```sh
npm ci && npm run lint && npm test && npm run build
```

- `npm run lint` runs oxlint over the server and frontend sources.
- `npm test` runs the server's Vitest unit specs.
- `npm run test:integration --workspace server` runs the integration specs and needs a database.
- `npm run build` builds the frontend, then the server.

## Database

Prisma commands are exposed as scripts: `npm run prisma:generate`, `npm run prisma:migrate:dev` and `npm run prisma:migrate:deploy`. Change `schema.prisma`, then generate a migration with `prisma:migrate:dev`.

## Android

From `app/frontend`: `npm run cap:sync` syncs the web build into the Android project, and `npm run cap:open` opens it in Android Studio.

Back to the [docs home](README.md).