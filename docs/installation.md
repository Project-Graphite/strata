# Installation

This page covers running the Strata development stack locally with Docker Compose, checking that it works, and updating or removing it.

## Requirements

| Component | Version | Notes |
| :--- | :--- | :--- |
| Docker with Compose | a current release | Builds and runs the whole stack. |
| Git | any | Clones the repository. |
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
| `postgres` | PostgreSQL database | not published |
| `redis` | Redis | not published |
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
