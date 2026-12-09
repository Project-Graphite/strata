# Spaces and items

This page lists the HTTP routes for Spaces, invitations, items, tags, share links, watchers, activity, search and tidy rules.

Paths are relative to `/api/v1`. See [Reference](README.md) for the Auth column and rate limits.

## Spaces

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/spaces` | `spaces:read` | List the Spaces of the user. |
| POST | `/spaces` | `spaces:write` | Create a Space. Limit 30 per hour. |
| GET | `/spaces/:id` | `spaces:read` | Read a Space. |
| PATCH | `/spaces/:id` | `spaces:write` | Update a Space. |
| DELETE | `/spaces/:id` | `spaces:write` | Delete a Space. |
| GET | `/spaces/:id/settings` | `spaces:read` | Read the Space settings. |
| PATCH | `/spaces/:id/settings` | `spaces:write` | Update the Space settings. |
| GET | `/spaces/:id/storage` | `spaces:read` | Storage figures of the Space. |
| PUT | `/spaces/:id/archive` | `spaces:write` | Archive a Space. |
| DELETE | `/spaces/:id/archive` | `spaces:write` | Unarchive a Space. |
| POST | `/spaces/:id/transfer` | `spaces:write` | Transfer ownership. |
| GET | `/spaces/:id/members` | `spaces:read` | List members. |
| PATCH | `/spaces/:id/members/:userId` | `spaces:write` | Change a member's role (`owner`, `editor`, `viewer`). |
| DELETE | `/spaces/:id/members/:userId` | `spaces:write` | Remove a member. |
| GET | `/spaces/:spaceId/activity` | `spaces:read` | Activity feed of the Space. |

## Invitations

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| POST | `/invitations` | `spaces:write` | Invite a person to Strata. Limit 20 per day. |
| GET | `/invitations` | `spaces:read` | Invitations the user sent. |
| GET | `/invitations/lookup/:code` | Public | Look up an invitation by code. Limit 60 per hour. |
| POST | `/invitations/redeem` | `spaces:write` | Redeem an invitation code. Limit 30 per hour. |
| DELETE | `/invitations/:id` | `spaces:write` | Withdraw an invitation. |
| POST | `/invitations/:id/accept` | `spaces:write` | Accept an invitation. |
| POST | `/invitations/:id/decline` | `spaces:write` | Decline an invitation. |
| GET | `/me/invitations` | `spaces:read` | Invitations the user received. |
| POST | `/spaces/:spaceId/invitations` | `spaces:write` | Invite a person to a Space. Limit 20 per day. |
| GET | `/spaces/:spaceId/invitations` | `spaces:read` | Invitations of a Space. |

## Items

Items are the common record behind pages, tasks, events, boards, files, lists, bookmarks, goals, people, recipes and folders.

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/spaces/:spaceId/items` | `items:read` | List the items of a Space. |
| GET | `/trash` | `items:read` | List trashed items. |
| GET | `/items/:id` | `items:read` | Read an item. |
| PATCH | `/items/:id` | `items:write` | Update an item. |
| DELETE | `/items/:id` | `items:write` | Delete an item permanently. |
| POST | `/items/:id/trash` | `items:write` | Move an item to the trash. |
| POST | `/items/:id/restore` | `items:write` | Restore an item from the trash. |
| PUT | `/items/:id/tags` | `items:write` | Set the tags of an item. |
| GET | `/items/:id/links` | `items:read` | List links of an item. |
| POST | `/items/:id/links` | `items:write` | Link two items (`mention`, `reference`, `attachment`, `relates`, `blocks`, `duplicates`). |
| DELETE | `/items/:id/links/:linkId` | `items:write` | Remove a link. |

## Tags

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/tags` | `spaces:read` | List personal tags. |
| POST | `/me/tags` | `items:write` | Create a personal tag. Limit 300 per hour. |
| GET | `/spaces/:spaceId/tags` | `spaces:read` | List the tags of a Space. |
| POST | `/spaces/:spaceId/tags` | `items:write` | Create a tag in a Space. Limit 300 per hour. |
| PATCH | `/tags/:id` | `items:write` | Update a tag. |
| DELETE | `/tags/:id` | `items:write` | Delete a tag. |

## Share links

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| POST | `/items/:id/share-links` | `items:write` | Create a share link with `view` or `edit` access. Limit 100 per day. |
| GET | `/items/:id/share-links` | `items:read` | List the share links of an item. |
| PATCH | `/items/:id/share-links/:linkId` | `items:write` | Update a share link. |
| DELETE | `/items/:id/share-links/:linkId` | `items:write` | Revoke a share link. |
| GET | `/share/:code` | Public | Open a shared item. Limit 120 per hour. |
| GET | `/share/:code/folder` | Public | List the contents of a shared folder. Limit 120 per hour. |
| GET | `/share/:code/files/:fileId` | Public | Download a file from a shared item. Limit 600 per hour. |
| POST | `/share/:code/rsvp` | Public | Answer an event RSVP through a share link. Limit 30 per hour. |

## Watchers

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/items/:id/watchers` | `items:read` | Watch status of an item. |
| DELETE | `/items/:id/watch` | `items:read` | Stop watching an item. |

## Search

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/search` | `items:read` | Search items with the query parameter `q`. Limit 600 per hour. |

## Tidy

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/tidy/scan` | `items:read` | Scan for items the rules match. |
| POST | `/tidy/preview` | `items:read` | Preview the effect of a tidy action. |
| POST | `/tidy/apply` | `items:write` | Apply a tidy action. |
| GET | `/tidy/history` | `items:read` | List applied batches. |
| POST | `/tidy/history/:id/undo` | `items:write` | Undo a batch. |
| GET | `/spaces/:spaceId/tidy-rules` | `items:read` | List the tidy rules of a Space. |
| POST | `/spaces/:spaceId/tidy-rules` | `items:write` | Create a tidy rule in a Space. |
| GET | `/me/tidy-rules` | `items:read` | List personal tidy rules. |
| POST | `/me/tidy-rules` | `items:write` | Create a personal tidy rule. |
| PATCH | `/tidy-rules/:id` | `items:write` | Update a tidy rule. |
| DELETE | `/tidy-rules/:id` | `items:write` | Delete a tidy rule. |
| GET | `/tidy-rules/:id/matches` | `items:read` | List the items a rule matches. |
