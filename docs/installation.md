# Installation

This page covers running the Strata development stack locally with Docker Compose, checking that it works, and updating or removing it. To run Strata on your own server for other people, see [Host it yourself](#host-it-yourself).

## Requirements

| Component | Version | Notes |
| :--- | :--- | :--- |
| Docker with Compose | Current release | Builds and runs the whole stack. |
| Git | Any | Clones the repository. |
| PostgreSQL | 18 | Provided by `compose.yaml` (`postgres:18-alpine`). |
| Redis | 8.10 | Provided by `compose.yaml` (`redis:8.10-alpine`). |
| Node.js | 26 | Provided by the image (`node:26-alpine`). Needed on the host only to run commands outside Docker. |

## Install

1. Clone the repository.

   ```bash
   git clone https://github.com/Project-Graphite/strata.git
   cd strata
   ```

2. Build and start the stack.

   ```bash
   docker compose up -d --build
   ```

3. Open the app at `http://localhost:4104`.

The stack has five services.

| Service | Role | Host address |
| :--- | :--- | :--- |
| `app` | NestJS server, started with `npm run dev` after `npm run prisma:migrate:deploy` | `http://localhost:4102` |
| `frontend` | Vite dev server, proxies `/api` to `app` | `http://localhost:4104` |
| `postgres` | PostgreSQL database | Not published |
| `redis` | Redis | Not published |
| `mailpit` | Catches every email the server sends | `http://localhost:4125` |

The `app` service applies database migrations before it starts, so the schema is created automatically.

## Create the first account

1. Open `http://localhost:4104` and choose **Create account**.
2. Open Mailpit at `http://localhost:4125` and follow the verification link in the email.
3. Sign in.

Google sign-in, Google Calendar sync and Drive import stay off until the `GOOGLE_*` variables are set. See [Configuration](configuration.md).

## Verify the installation

```bash
curl http://localhost:4102/api/v1/health
curl http://localhost:4102/api/v1/ready
```

`/api/v1/health` returns `{"status":"ok"}` when the process is running. `/api/v1/ready` returns `{"status":"ready"}` when PostgreSQL and Redis both answer, and status `503` otherwise.

## Update

```bash
git pull
docker compose up -d --build
```

Pending migrations run when the `app` service starts.

## Uninstall

Stop the stack and keep the data:

```bash
docker compose down
```

Stop the stack and delete the `postgres-data`, `redis-data` and `files-data` volumes:

```bash
docker compose down -v
```

> [!WARNING]
> `docker compose down -v` permanently deletes the database and the uploaded files of the local stack.

## Host it yourself

`compose.prod.yaml` builds the production image and runs it with PostgreSQL and Redis. You need Docker with Compose, an SMTP server, and a reverse proxy that serves your address over HTTPS, passes WebSocket connections through and forwards to `127.0.0.1:3000`. The development `compose.yaml` above is not for this: it publishes the development servers and uses default secrets.

```bash
cp .env.example .env
docker compose -f compose.prod.yaml up -d --build
```

Fill in `.env` before starting Compose. All of `APP_URL`, `POSTGRES_PASSWORD`, `AUTH_ACCESS_TOKEN_SECRET`, `DATA_ENCRYPTION_KEY`, `EMAIL_HOST` and `DEFAULT_FROM_EMAIL` are required; Compose stops and names any missing variable.

Use only letters and numbers for `POSTGRES_PASSWORD` because it is embedded in a connection URL. PostgreSQL stores this password on first start, so changing it later also requires running `ALTER USER`.

Back up the `postgres-data` and `files-data` volumes together with `DATA_ENCRYPTION_KEY`.

Create and verify your own account first, then make it an admin:

```bash
docker compose -f compose.prod.yaml exec app npm run admin:grant --workspace server -- you@example.com
```

`SIGNUP_MODE` controls who can register, by email or with Google:

| Mode | New accounts |
| :--- | :--- |
| `open` (default) | Anyone |
| `invite` | Only the addresses in `INVITED_EMAILS` |
| `closed` | None |

Sign-up stays open in every mode until the first account is verified, so create and verify your own account before sharing the URL. The `inviteOnly` site setting still applies on top: when enabled, new accounts also need an invite link, though invite links do not override `SIGNUP_MODE`.

To apply `.env` changes or update after `git pull`, run the `docker compose` command again. Pending database migrations run automatically on startup. See [Configuration](configuration.md) for all settings.
