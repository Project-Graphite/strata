# Development

Development covers the repository layout, the commands for running and checking Strata, and the tests and CI checks that guard changes.

## Repository layout

| Path | Purpose |
| :--- | :--- |
| `app/` | npm workspace with the packages `server` and `frontend`, and the `Dockerfile`. |
| `app/server/` | NestJS API. |
| `app/server/src/` | One folder per module (`auth`, `tasks`, `spending` and others). |
| `app/server/prisma/` | `schema.prisma` and `migrations/`. |
| `app/server/test/` | Vitest specs (server and frontend), integration specs, load and soak scripts. |
| `app/frontend/` | React app. |
| `app/frontend/src/app/` | App shell, routes and the outage gate. |
| `app/frontend/src/modules/` | One folder per feature, with its pages, components and data. |
| `app/frontend/src/shared/` | API client, session, navigation and components used across features. |
| `app/frontend/src/ui/` | The UI kit. |
| `android/` | Native Android app (Kotlin and Compose), with its own Gradle wrapper. |
| `compose.yaml` | Local development stack. |
| `docs/` | This documentation. |
| `.github/workflows/` | CI: `pr.yml`, `main.yml`, `quality.yml`, `release.yml`. |

## Commands

Run these from `app/` unless a directory is stated.

| Command | Description |
| :--- | :--- |
| `docker compose up -d --build` | Start the local stack from the repository root. |
| `npm ci` | Install dependencies. |
| `npm run dev` | Start the server in watch mode (`nest start --watch`). |
| `npm run lint` | Run `oxlint` over `server/src`, `server/test` and `frontend/src`. |
| `npm test` | Run the server unit specs (`vitest run`). |
| `npm run test:integration --workspace server` | Run the integration specs. Needs `DATABASE_URL` pointing at a migrated PostgreSQL database, and Redis at `REDIS_URL`. |
| `npm run build` | Build the frontend, then the server. |
| `npm run prisma:generate` | Generate the Prisma client. |
| `npm run prisma:migrate:dev` | Create and apply a migration after a change to `schema.prisma`. |
| `npm run prisma:migrate:deploy` | Apply pending migrations. |
| `npm run test:load --workspace server` | Run `test/load.mjs`. |
| `npm run test:soak --workspace server` | Run `test/soak.mjs`. |
| `npm run check:bundle --workspace frontend` | Check the built bundle against its budget. Run after the frontend build. |
| `./gradlew testDebugUnitTest lintRelease assembleRelease` | In `android/`: test, lint and build the Android app. Needs JDK 21 and the Android SDK. |
| `./gradlew assembleDebug -Pserver=http://10.0.2.2:4102` | In `android/`: build an app that signs in to the local stack from an emulator. `-PversionName=<x.y.z>` sets the version and `-PreleasesUrl=<url>` the release list it updates from. Without a version the app never looks for updates. |
| `npm run admin:grant --workspace server -- <email> [--revoke]` | Grant or revoke the admin role. Runs the compiled command in `dist`, so build first. |
| `npm run system-manager:grant --workspace server -- <email> [--transfer]` | Grant the system manager role. `--transfer` takes the role from the current holder. The account must be verified and active. |

## Tests

- Server unit specs live in `app/server/test` and run with Vitest.
- Integration specs live in `app/server/test/integration` and need a database and Redis.
- Frontend specs live in `app/server/test/frontend` and run with the same `npm test` command. The frontend package has no test script of its own. Its other checks are the TypeScript build, the bundle budget and the `Quality` workflow (Lighthouse and axe).

## CI checks

| Workflow | Job | What it checks |
| :--- | :--- | :--- |
| `PR` | `Checks` | The organisation's reusable checks for the detected services. |
| `PR` | `Integration` | Applies migrations to PostgreSQL 18, checks that `schema.prisma` matches the migrations (`prisma migrate diff --exit-code`), runs the integration specs with Redis and verifies that a backup restores. |
| `PR` | `Bundle budget` | Builds the frontend and runs `check:bundle`. |
| `PR` | `Android APK` | When `android/` changes, runs the unit tests and lint and builds the release APK. |
| `PR` | `Images` | Builds the `server` image target. |
| `PR` | `Secrets` | Scans for committed secrets with Gitleaks. |
| `PR` | `Conventions` | The organisation's pull request checks. |
| `Quality` | `Lighthouse and axe` | Runs on pushes to `main` that touch `app/`, nightly at 02:00 UTC and on demand. |
