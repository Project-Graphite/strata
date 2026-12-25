# Data model

The data model is the set of PostgreSQL tables that Strata stores, defined in `app/server/prisma/schema.prisma` and created by the migrations in `app/server/prisma/migrations`.

Field names below are database column names. Every table is listed with its Prisma model name. Amounts are stored as integers in minor currency units (`*_minor`).

## Items

Pages, tasks, events, boards, files, lists, bookmarks, goals, people, recipes and folders share one `items` row. The kind-specific table (for example `tasks` or `events`) holds the rest of the record under the same `item_id`. An item belongs to a Space (`space_id`) or to a user (`owner_id`).

## Accounts and security

| Entity | Table | Fields |
| :--- | :--- | :--- |
| `User` | `users` | `id`, `email`, `handle`, `display_name`, `password_hash`, `verified_at`, `time_zone`, `time_format`, `tidy_summary`, `weekly_review`, `home_currency`, `muted_bank_regions`, `week_start`, `weekend_days`, `month_start_day`, `budgets_enabled`, `features`, `email_kinds`, `app_order`, `task_composer`, `inbox_muted`, `journal_reminder`, `calendar_feed_hash`, `avatar_id`, `is_active`, `role`, `created_at`, `updated_at` |
| `VerificationToken` | `verification_tokens` | `id`, `user_id`, `purpose`, `email`, `token_hash`, `expires_at`, `created_at` |
| `RefreshSession` | `refresh_sessions` | `id`, `user_id`, `token_hash`, `device_hash`, `device_label`, `signed_in_at`, `last_used_at`, `expires_at`, `revoked_at`, `created_at` |
| `TwoStepCredential` | `two_step_credentials` | `user_id`, `secret_encrypted`, `confirmed_at`, `last_used_step`, `created_at` |
| `RecoveryCode` | `recovery_codes` | `id`, `user_id`, `code_hash`, `used_at`, `created_at` |
| `KnownDevice` | `known_devices` | `user_id`, `device_hash`, `first_seen_at` |
| `SignInChallenge` | `sign_in_challenges` | `id`, `user_id`, `token_hash`, `attempts`, `expires_at`, `created_at` |
| `AccessToken` | `access_tokens` | `id`, `user_id`, `space_id`, `name`, `token_hash`, `scopes`, `last_used_at`, `expires_at`, `revoked_at`, `created_at` |
| `AuditEvent` | `audit_events` | `id`, `user_id`, `actor_id`, `action`, `data`, `created_at` |
| `SiteSettings` | `site_settings` | `id`, `invite_only`, `file_quota_mb`, `updated_at` |
| `PushSubscription` | `push_subscriptions` | `id`, `user_id`, `endpoint`, `p256dh`, `auth`, `kinds`, `created_at`, `last_used_at` |
| `InboxNotification` | `inbox_notifications` | `id`, `user_id`, `kind`, `title`, `body`, `link`, `read_at`, `emailed_at`, `shown`, `created_at` |
| `Dashboard` | `dashboards` | `id`, `user_id`, `name`, `position`, `layout`, `show_from`, `show_until`, `show_on`, `created_at`, `updated_at` |

## Spaces and sharing

| Entity | Table | Fields |
| :--- | :--- | :--- |
| `Space` | `spaces` | `id`, `name`, `color`, `slug`, `archived_at`, `description`, `defaults`, `created_by`, `created_at`, `updated_at` |
| `SpaceMember` | `space_members` | `space_id`, `user_id`, `role`, `joined_at` |
| `Invitation` | `invitations` | `id`, `kind`, `space_id`, `role`, `email`, `invitee_id`, `token_hash`, `inviter_id`, `note`, `max_uses`, `use_count`, `expires_at`, `revoked_at`, `created_at` |
| `InvitationRedemption` | `invitation_redemptions` | `invitation_id`, `user_id`, `redeemed_at` |
| `ShareLink` | `share_links` | `id`, `item_id`, `access`, `token_hash`, `slug`, `expires_at`, `revoked_at`, `created_by`, `created_at` |
| `ItemWatcher` | `item_watchers` | `item_id`, `user_id`, `created_at` |
| `PageGrant` | `page_grants` | `item_id`, `user_id`, `role`, `created_by`, `created_at`, `updated_at` |
| `ActivityEvent` | `activity_events` | `id`, `space_id`, `owner_id`, `actor_id`, `item_id`, `verb`, `data`, `created_at` |
| `Webhook` | `webhooks` | `id`, `user_id`, `space_id`, `url_sealed`, `host`, `secret_sealed`, `events`, `active`, `cursor`, `created_at` |
| `WebhookDelivery` | `webhook_deliveries` | `id`, `webhook_id`, `activity_id`, `event`, `payload`, `status`, `error`, `attempts`, `delivered_at`, `created_at` |

## Items, files and tidy

| Entity | Table | Fields |
| :--- | :--- | :--- |
| `Item` | `items` | `id`, `space_id`, `owner_id`, `folder_id`, `kind`, `title`, `created_by`, `updated_by`, `archived_at`, `trashed_at`, `created_at`, `updated_at` |
| `Tag` | `tags` | `id`, `space_id`, `owner_id`, `name`, `color`, `created_at` |
| `ItemTag` | `item_tags` | `item_id`, `tag_id` |
| `ItemLink` | `item_links` | `id`, `source_item_id`, `target_item_id`, `kind`, `created_by`, `created_at` |
| `SearchDocument` | `search_documents` | `item_id`, `space_id`, `owner_id`, `title`, `body_text`, `updated_at` |
| `File` | `files` | `item_id`, `sha256`, `original_name`, `mime_type`, `size_bytes`, `width`, `height`, `uploaded_by`, `created_at` |
| `FileBlob` | `file_blobs` | `sha256`, `size_bytes`, `created_at` |
| `ScheduledJob` | `scheduled_jobs` | `id`, `kind`, `run_at`, `payload`, `claimed_at`, `attempts`, `last_error`, `done_at`, `failed_at`, `created_at` |
| `TidyRule` | `tidy_rules` | `id`, `space_id`, `created_by`, `title_contains`, `kind`, `file_type`, `tag_id`, `enabled`, `checked_until`, `created_at` |
| `TidyBatch` | `tidy_batches` | `id`, `user_id`, `action`, `tag_id`, `rule_id`, `item_count`, `created_at`, `undone_at` |
| `TidyChange` | `tidy_changes` | `batch_id`, `item_id` |

## Tasks and agenda

| Entity | Table | Fields |
| :--- | :--- | :--- |
| `Task` | `tasks` | `item_id`, `list_id`, `parent_id`, `due_date`, `due_time`, `time_zone`, `repeat_rule`, `reminder_minutes`, `assignee_id`, `priority`, `position`, `status`, `type`, `column_id`, `description`, `completed_at`, `done_from_status`, `done_from_column_id` |
| `TaskColumn` | `task_columns` | `id`, `space_id`, `owner_id`, `list_id`, `name`, `position`, `created_at` |
| `TaskListView` | `task_list_views` | `item_id`, `view` |
| `Event` | `events` | `item_id`, `starts_on`, `start_time`, `ends_on`, `end_time`, `time_zone`, `repeat_rule`, `excluded_dates`, `location`, `meeting_url`, `description`, `reminder_minutes` |
| `EventGuest` | `event_guests` | `id`, `item_id`, `name`, `email`, `token_hash`, `response`, `note`, `invited_at`, `responded_at` |
| `EventPollOption` | `event_poll_options` | `id`, `item_id`, `starts_on`, `start_time`, `created_at` |
| `EventPollVote` | `event_poll_votes` | `id`, `option_id`, `user_id`, `guest_id`, `answer` |
| `CalendarSubscription` | `calendar_subscriptions` | `id`, `user_id`, `name`, `url_sealed`, `host`, `last_fetched_at`, `last_error`, `created_at` |
| `SubscribedEvent` | `subscribed_events` | `id`, `subscription_id`, `uid`, `title`, `starts_on`, `start_time`, `ends_on`, `end_time`, `time_zone`, `repeat_rule`, `location`, `description`, `meeting_url`, `organizer` |
| `GoogleAccount` | `google_accounts` | `id`, `user_id`, `subject`, `email`, `refresh_token_sealed`, `scopes`, `calendar_synced_at`, `calendar_syncing_until`, `created_at` |
| `GoogleCalendar` | `google_calendars` | `id`, `user_id`, `calendar_id`, `name`, `color`, `writable`, `is_default`, `sync_token`, `last_synced_at`, `last_error`, `created_at` |
| `GoogleEvent` | `google_events` | `id`, `calendar_id`, `item_id`, `event_id`, `recurring_event_id`, `original_starts_on`, `etag`, `strata_hash`, `from_google`, `unreadable_rule` |

## Pages

| Entity | Table | Fields |
| :--- | :--- | :--- |
| `Note` | `notes` | `item_id`, `parent_id`, `position`, `icon`, `pinned_at`, `template`, `quick`, `narrow`, `cover_id`, `cover_alt`, `slug` |
| `NoteDocument` | `note_documents` | `item_id`, `state`, `thumbnail`, `updated_at` |
| `NoteVersion` | `note_versions` | `id`, `item_id`, `state`, `created_by`, `created_at` |
| `DatabaseSchema` | `database_schemas` | `item_id`, `properties`, `view`, `group_by`, `date_by`, `updated_at` |
| `NoteProperty` | `note_properties` | `item_id`, `property_id`, `value` |
| `NoteComment` | `note_comments` | `id`, `item_id`, `parent_id`, `author_id`, `block_id`, `body`, `document`, `resolved_at`, `resolved_by_id`, `edited_at`, `created_at` |
| `CommentReaction` | `comment_reactions` | `comment_id`, `user_id`, `emoji`, `created_at` |
| `Bookmark` | `bookmarks` | `item_id`, `url`, `site_name`, `description`, `read_at`, `article` |

## Habits, journal and personal records

| Entity | Table | Fields |
| :--- | :--- | :--- |
| `Habit` | `habits` | `id`, `user_id`, `name`, `per_week`, `position`, `created_at` |
| `HabitCheckIn` | `habit_check_ins` | `habit_id`, `user_id`, `day`, `created_at` |
| `JournalEntry` | `journal_entries` | `user_id`, `day`, `note_id`, `mood`, `updated_at` |
| `WeeklyReview` | `weekly_reviews` | `note_id`, `user_id`, `created_at` |
| `Goal` | `goals` | `item_id`, `period`, `starts_on`, `ends_on`, `status`, `why`, `target`, `current`, `unit` |
| `GoalHabit` | `goal_habits` | `goal_id`, `habit_id` |
| `Person` | `people` | `item_id`, `relationship`, `birthday_month`, `birthday_day`, `birth_year`, `email`, `phone`, `notes`, `gift_ideas` |
| `Recipe` | `recipes` | `item_id`, `servings`, `prep_minutes`, `cook_minutes`, `ingredients`, `steps`, `source_url` |
| `MealPlanEntry` | `meal_plan_entries` | `id`, `user_id`, `day`, `meal`, `recipe_id`, `note`, `position`, `created_at` |

## Spending and subscriptions

| Entity | Table | Fields |
| :--- | :--- | :--- |
| `MoneyAccount` | `money_accounts` | `id`, `user_id`, `name`, `kind`, `institution`, `handle`, `funded_by_account_id`, `colour`, `icon`, `currency`, `senders`, `balance_minor`, `balance_at`, `credit_limit_minor`, `due_day`, `due_reminded_on`, `position`, `archived_at`, `created_at`, `updated_at` |
| `AccountBalance` | `account_balances` | `id`, `account_id`, `balance_minor`, `recorded_at`, `source` |
| `Card` | `cards` | `id`, `account_id`, `last4`, `network`, `kind`, `label`, `expires_on`, `position`, `created_at` |
| `Expense` | `expenses` | `id`, `user_id`, `title`, `amount_minor`, `currency`, `spent_on`, `occurred_at`, `category`, `payment_label`, `note`, `direction`, `kind`, `status`, `merchant`, `merchant_id`, `source`, `reference`, `capture_id`, `account_id`, `to_account_id`, `card_id`, `card_digits`, `transfer_pair_id`, `trashed_at`, `created_at`, `updated_at` |
| `Merchant` | `merchants` | `id`, `user_id`, `name`, `aliases`, `category`, `icon`, `ignore`, `created_at`, `updated_at` |
| `SenderRule` | `sender_rules` | `id`, `user_id`, `pattern`, `account_id`, `card_id`, `to_account_id`, `ignore`, `card_digits`, `confidence`, `created_at`, `updated_at` |
| `CapturedMessage` | `captured_messages` | `id`, `user_id`, `sender`, `text_sealed`, `hash`, `status`, `suggestion`, `parser_version`, `template_id`, `confidence`, `expense_id`, `received_at`, `created_at` |
| `ParserReport` | `parser_reports` | `id`, `user_id`, `capture_id`, `sender`, `institution`, `text`, `parser_version`, `template_id`, `parsed`, `corrected`, `created_at` |
| `SpendingCategory` | `spending_categories` | `id`, `user_id`, `name`, `colour`, `icon`, `kind`, `position` |
| `SpendingPlan` | `spending_plans` | `user_id`, `budget_minor`, `currency`, `rollover`, `updated_at` |
| `Budget` | `budgets` | `id`, `user_id`, `category`, `amount_minor`, `currency`, `created_at`, `updated_at` |
| `BudgetAlert` | `budget_alerts` | `id`, `user_id`, `category`, `period`, `level`, `created_at` |
| `InstallmentPlan` | `installment_plans` | `id`, `user_id`, `account_id`, `name`, `currency`, `monthly_minor`, `count`, `first_due_on`, `paid_count`, `reminder_days`, `reminded_on`, `missed_on`, `created_at`, `updated_at` |
| `SavingsGoal` | `savings_goals` | `id`, `user_id`, `account_id`, `name`, `currency`, `target_minor`, `saved_minor`, `due_on`, `created_at`, `updated_at` |
| `Asset` | `assets` | `id`, `user_id`, `name`, `kind`, `currency`, `value_minor`, `rate_percent`, `matures_on`, `created_at`, `updated_at` |
| `SpendingBackup` | `spending_backup` | `id`, `source`, `row`, `created_at` |
| `Subscription` | `subscriptions` | `id`, `user_id`, `name`, `amount_minor`, `currency`, `repeat_rule`, `start_date`, `next_renewal`, `time_zone`, `trial_ends_on`, `notice_days`, `category`, `payment_label`, `cancel_url`, `support_url`, `used_by`, `reminder_days`, `last_used_on`, `cancelled_on`, `created_at`, `updated_at` |
| `SubscriptionPrice` | `subscription_prices` | `id`, `subscription_id`, `amount_minor`, `currency`, `effective_from`, `created_at` |
| `ExchangeRate` | `exchange_rates` | `currency`, `per_euro`, `published_on`, `source`, `updated_at` |

## Enumerations

| Enumeration | Values |
| :--- | :--- |
| `UserRole` | `member`, `admin`, `system_manager` |
| `SpaceRole` | `owner`, `editor`, `viewer` |
| `ItemKind` | `note`, `task`, `event`, `board`, `file`, `list`, `bookmark`, `goal`, `person`, `recipe`, `folder` |
| `LinkKind` | `mention`, `reference`, `attachment`, `relates`, `blocks`, `duplicates` |
| `TaskStatus` | `open`, `in_progress`, `done` |
| `InvitationKind` | `app`, `space` |
| `ShareAccess` | `view`, `edit` |
| `PageRole` | `view`, `comment`, `edit`, `manage` |
| `GuestResponse` | `pending`, `yes`, `no`, `maybe` |
| `TidyAction` | `archive`, `trash`, `tag` |
| `TokenPurpose` | `verify_email`, `change_email`, `reset_password` |
