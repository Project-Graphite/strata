# Account and security

This page lists the HTTP routes for authentication, the signed-in account, sessions, two-step sign-in, access tokens, webhooks, notifications, dashboards and administration.

Paths are relative to `/api/v1`. See [Reference](README.md) for the Auth column and rate limits.

## Authentication

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/auth/sign-up` | Public | `{ mode }`: `open`, `invite` or `closed`, from `SIGNUP_MODE`. |
| POST | `/auth/register` | Public | Create an account. Limit 5 per hour. |
| POST | `/auth/verify-email` | Public | Confirm an email address with a token. Limit 20 per hour. |
| POST | `/auth/resend-verification` | Public | Send the verification email again. Limit 5 per hour. |
| POST | `/auth/forgot-password` | Public | Send a password reset email. Limit 5 per hour. |
| POST | `/auth/reset-password` | Public | Set a new password with a reset token. Limit 10 per hour. |
| POST | `/auth/login` | Public | Sign in. Limit 10 per 15 minutes. |
| POST | `/auth/two-step` | Public | Complete sign-in with a two-step code or recovery code. Limit 10 per 15 minutes. |
| POST | `/auth/password` | Session | Change the password. Limit 10 per hour. |
| POST | `/auth/refresh` | Public | Issue a new access token from the `strata_refresh` cookie. Limit 600 per 15 minutes. |
| POST | `/auth/logout` | Public | End the session and clear the cookie. |
| GET | `/auth/google` | Public | Report whether Google sign-in is configured. |
| POST | `/auth/google/start` | Public | Begin Google sign-in. Limit 30 per 15 minutes. |
| POST | `/auth/google/connect` | Session | Link a Google account to the signed-in account. Limit 30 per hour. |
| POST | `/auth/google/finish` | Public | Finish a Google sign-in. Limit 30 per 15 minutes. |
| POST | `/auth/google/existing` | Public | Link a Google identity to an existing account. Limit 10 per 15 minutes. |
| POST | `/auth/google/new` | Public | Create an account from a Google identity. Limit 5 per hour. |

Registration takes `email`, `handle` (3 to 32 characters), `displayName` (1 to 80), `password` (12 to 128) and an optional `invite`.

## Account

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me` | `account:read` | The signed-in user. |
| PATCH | `/me` | `account:write` | Update the profile. |
| DELETE | `/me` | Session | Delete the account. Limit 5 per hour. |
| POST | `/me/email` | Session | Change the email address. Limit 5 per hour. |
| GET | `/me/export` | Session | Export the account data. Limit 10 per hour. |
| GET | `/me/home` | `account:read` | The summary for the Home dashboard. |
| GET | `/me/audit` | Session | Audit events of the account. |
| GET | `/me/api-reference` | `account:read` | API routes grouped by scope. |
| PUT | `/me/avatar` | `account:write` | Set the avatar. Limit 30 per day. |
| DELETE | `/me/avatar` | `account:write` | Remove the avatar. |
| GET | `/users/:id/avatar` | `account:read` | Read a user's avatar. |

## Two-step sign-in and sessions

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/two-step` | Session | Two-step sign-in status. |
| POST | `/me/two-step/setup` | Session | Start setup. Limit 10 per hour. |
| POST | `/me/two-step/confirm` | Session | Confirm setup with a code. Limit 10 per hour. |
| DELETE | `/me/two-step` | Session | Turn two-step sign-in off. Limit 10 per hour. |
| POST | `/me/two-step/recovery-codes` | Session | Generate new recovery codes. Limit 10 per hour. |
| GET | `/me/sessions` | Session | List signed-in devices. |
| DELETE | `/me/sessions` | Session | Revoke every other session. |
| DELETE | `/me/sessions/:id` | Session | Revoke one session. |

## Access tokens

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/tokens` | Session | List active tokens. |
| POST | `/me/tokens` | Session | Create a token. The response includes the token value once. Limit 20 per hour. |
| PATCH | `/me/tokens/:id` | Session | Rename a token or change its scopes. Limit 30 per hour. |
| DELETE | `/me/tokens/:id` | Session | Revoke a token. |

## Webhooks

A user can hold 10 webhooks. Each delivery is a `POST` to the registered address with the headers `X-Strata-Event`, `X-Strata-Delivery`, `X-Strata-Timestamp` and `X-Strata-Signature`. The signature is `sha256=` followed by the hex HMAC-SHA256 of `<timestamp>.<body>` with the webhook secret.

Events: `space.updated`, `member.joined`, `member.left`, `member.removed`, `member.role_changed`, `item.created`, `item.updated`, `item.trashed`, `item.restored`, `item.deleted`, `task.completed`, `task.reopened`, `tag.created`, `tag.updated`, `tag.deleted`.

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/webhooks` | Session | List webhooks. |
| POST | `/me/webhooks` | Session | Create a webhook with `url`, `events` and an optional `spaceId`. Limit 20 per hour. |
| PATCH | `/me/webhooks/:id` | Session | Change `active` or `events`. |
| DELETE | `/me/webhooks/:id` | Session | Delete a webhook. |
| GET | `/me/webhooks/:id/deliveries` | Session | Recent deliveries. |
| POST | `/me/webhooks/:id/ping` | Session | Send a test delivery. Limit 30 per hour. |

## Notifications

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/inbox` | `account:read` | List notifications. |
| GET | `/me/inbox/summary` | `account:read` | Unread count and summary. |
| POST | `/me/inbox/read` | `account:write` | Mark all as read. |
| PATCH | `/me/inbox/:id` | `account:write` | Set the read state of one notification. |
| GET | `/push/key` | Session | The web push public key. |
| PUT | `/me/push-subscriptions` | Session | Save a push subscription. |
| POST | `/me/push-subscriptions/find` | Session | Look up a push subscription. |
| GET | `/me/push-subscriptions` | Session | List push devices. |
| DELETE | `/me/push-subscriptions/:id` | Session | Remove one push device. |
| DELETE | `/me/push-subscriptions` | Session | Remove the push subscription. |

A push message is `{"kind", "title", "link"}`.

## Dashboards and widgets

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/dashboards` | `account:read` | List dashboards. |
| POST | `/me/dashboards` | `account:write` | Create a dashboard. |
| PATCH | `/me/dashboards/:id` | `account:write` | Update a dashboard. |
| DELETE | `/me/dashboards/:id` | `account:write` | Delete a dashboard. |
| GET | `/widgets/weather` | `account:read` | Weather widget data. Limit 120 per hour. |
| GET | `/widgets/places` | `account:read` | Places widget data. Limit 60 per hour. |
| GET | `/widgets/feed` | `account:read` | Feed widget data. Limit 120 per hour. |

## Administration

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/site` | Public | Site settings (`inviteOnly`, `fileQuotaMb`). |
| PATCH | `/admin/site` | Admin | Change site settings. |
| GET | `/admin/users` | Admin | List users. |
| GET | `/admin/parser-reports` | Admin | Reports about bank message parsing. |
