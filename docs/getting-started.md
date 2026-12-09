# Getting started

Strata needs Docker. The repository's `compose.yaml` starts the whole development stack.

```sh
docker compose up -d --build
```

| Address | What it is |
| :--- | :--- |
| `http://localhost:4104` | the app, served through Vite |
| `http://localhost:4102` | the server directly |
| `http://localhost:4125` | Mailpit, which catches every email sent locally |

The stack has five services: `app` (the NestJS server), `frontend` (the Vite dev server), `postgres`, `redis` and `mailpit`. The `app` service runs `npm run prisma:migrate:deploy` before it starts, so the database schema is created for you.

## First sign-in

1. Open the app and choose **Create account**.
2. Strata sends a verification email. Open Mailpit and follow the link in it.
3. Sign in.

Google sign-in, Google Calendar sync and Drive import stay off until the `GOOGLE_*` settings are filled in. See [Configuration](configuration.md).

Next: [Using Strata](usage.md).