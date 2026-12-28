# Spending and subscriptions

This page lists the HTTP routes for accounts, cards, expenses, budgets, bank message captures, instalments, savings goals, net worth, subscriptions and exchange rates.

Paths are relative to `/api/v1`. See [Reference](README.md) for the Auth column and rate limits. Routes that do not state a limit use the default write limit.

## Currency conversion

Totals are shown in the home currency. Without one, Strata uses the currency of the spending plan, then of the oldest budget, account, transaction or asset, in that order.

Each transaction is converted at the rate of its own day. Days before the first stored rate use the latest one. Balances of accounts and assets use the latest rate. `min` and `max` on `/me/expenses` are in the shown currency.

## Expenses and budgets

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/spending` | `items:read` | Spending summary of a month. |
| GET | `/me/spending/insights` | `items:read` | Spending insights. |
| PUT | `/me/spending-plan` | `items:write` | Save the spending plan. |
| GET | `/me/expenses` | `items:read` | List transactions. |
| POST | `/me/expenses` | `items:write` | Create a transaction. |
| PATCH | `/me/expenses` | `items:write` | Update several transactions. |
| GET | `/me/expenses/export` | `items:read` | Export transactions as CSV (`transactions.csv`). |
| POST | `/me/expenses/import` | `items:write` | Import transactions. |
| POST | `/me/expenses/import/check` | `items:read` | Check an import before running it. |
| GET | `/me/expenses/trash` | `items:read` | List trashed transactions. |
| POST | `/me/expenses/trash` | `items:write` | Move transactions to the trash. |
| POST | `/me/expenses/restore` | `items:write` | Restore transactions from the trash. |
| POST | `/me/expenses/delete` | `items:write` | Delete transactions permanently. |
| GET | `/expenses/:id` | `items:read` | Read a transaction. |
| PATCH | `/expenses/:id` | `items:write` | Update a transaction. |
| PUT | `/me/budgets/:category` | `items:write` | Set the budget of a category. |
| DELETE | `/me/budgets/:category` | `items:write` | Remove the budget of a category. |

## Accounts and cards

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/accounts` | `items:read` | List accounts. |
| POST | `/me/accounts` | `items:write` | Create an account. |
| PATCH | `/accounts/:id` | `items:write` | Update an account. |
| DELETE | `/accounts/:id` | `items:write` | Delete an account. |
| POST | `/accounts/:id/reconcile` | `items:write` | Reconcile an account balance. |
| POST | `/accounts/:id/cards` | `items:write` | Add a card to an account. |
| GET | `/me/cards` | `items:read` | List cards. |
| GET | `/me/cards/seen` | `items:read` | List card numbers seen in captured messages. |
| DELETE | `/me/cards/seen/:digits` | `items:write` | Forget a seen card. |
| PATCH | `/cards/:id` | `items:write` | Update a card. |
| DELETE | `/cards/:id` | `items:write` | Delete a card. |

## Categories and merchant rules

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/spending-categories` | `items:read` | List spending categories. |
| PUT | `/me/spending-categories` | `items:write` | Save spending categories. |
| GET | `/me/merchant-rules` | `items:read` | List merchant rules. |
| POST | `/me/merchant-rules` | `items:write` | Create a merchant rule. |
| PATCH | `/merchant-rules/:id` | `items:write` | Update a merchant rule. |
| DELETE | `/merchant-rules/:id` | `items:write` | Delete a merchant rule. |

## Bank message captures

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| POST | `/me/captures` | `spending:capture` | Receive a bank message from the Android app. Limit 300 per hour. |
| POST | `/me/captures/device` | Session | Connect a capture device. Limit 30 per hour. |
| GET | `/me/captures` | `items:read` | List pending captures. |
| POST | `/me/captures/record` | `items:write` | Record all complete pending captures. Returns `{ recorded }` with the count. |
| POST | `/captures/:id/record` | `items:write` | Record a capture as a transaction. |
| POST | `/captures/:id/ignore` | `items:write` | Ignore a capture. |
| GET | `/me/sender-rules` | `items:read` | List sender rules. |
| PATCH | `/sender-rules/:id` | `items:write` | Update a sender rule. |
| DELETE | `/sender-rules/:id` | `items:write` | Delete a sender rule. |
| GET | `/admin/parser-reports` | Admin | List reports about bank message parsing. |
| GET | `/me/bank-regions` | Session | `{ regions, available }`: enabled bank-format countries and all supported countries. |
| PUT | `/me/bank-regions` | Session | Set enabled bank regions with `{ regions }`. |

A capture is recorded automatically when its account, amount, currency and direction are known. Merchants without a category default to `other` and update once matched by a merchant rule. A capture stays pending when:

- no account matches it, or its amount, currency or direction could not be parsed;
- it looks like a transfer between two of your accounts that has not been confirmed before;
- it pays a credit card and the paying account is unknown;
- its bank format is not yet recognised (confirming one message teaches Strata the format so later matches record automatically).

Recording a capture re-evaluates other pending captures unless `remember: false` is sent. A capture matching a manual transaction from the same day, amount and account is merged with it.

Bank regions use two-letter country codes (currently `EG` for Egypt), all enabled by default. PayPal, Payoneer and nSave are always supported, and messages from other senders use general parsing rules. Amounts are recognised in every ISO 4217 currency; codes other than EGP, USD, EUR, GBP, SAR, AED, KWD and QAR must be uppercase.

## Instalments, savings goals and net worth

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/installments` | `items:read` | List instalment plans. |
| POST | `/me/installments` | `items:write` | Create an instalment plan. |
| PATCH | `/installments/:id` | `items:write` | Update an instalment plan. |
| POST | `/installments/:id/paid` | `items:write` | Record an instalment as paid. |
| DELETE | `/installments/:id` | `items:write` | Delete an instalment plan. |
| GET | `/me/savings-goals` | `items:read` | List savings goals. |
| POST | `/me/savings-goals` | `items:write` | Create a savings goal. |
| PATCH | `/savings-goals/:id` | `items:write` | Update a savings goal. |
| POST | `/savings-goals/:id/add` | `items:write` | Add an amount to a savings goal. |
| DELETE | `/savings-goals/:id` | `items:write` | Delete a savings goal. |
| GET | `/me/net-worth` | `items:read` | Net worth summary. |
| POST | `/me/assets` | `items:write` | Create an asset. |
| PATCH | `/assets/:id` | `items:write` | Update an asset. |
| DELETE | `/assets/:id` | `items:write` | Delete an asset. |

A captured payment of a plan's monthly amount marks the plan's next instalment as paid when it is due within 14 days of the payment. Net worth leaves out archived accounts.

## Subscriptions

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/me/subscriptions` | `items:read` | List subscriptions. |
| POST | `/me/subscriptions` | `items:write` | Create a subscription. |
| GET | `/subscriptions/summary` | `items:read` | Next renewals and the monthly total. |
| GET | `/subscriptions/:id` | `items:read` | Read a subscription. |
| GET | `/subscriptions/:id/prices` | `items:read` | Price history. |
| PATCH | `/subscriptions/:id` | `items:write` | Update a subscription. |
| DELETE | `/subscriptions/:id` | `items:write` | Delete a subscription. |
| POST | `/subscriptions/:id/used` | `items:write` | Mark a subscription as used. |
| POST | `/subscriptions/:id/cancel` | `items:write` | Cancel a subscription. |
| POST | `/subscriptions/:id/resume` | `items:write` | Resume a subscription. |

## Exchange rates

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| GET | `/exchange-rates` | `items:read` | List currencies with exchange rates. |

Rates come from the European Central Bank. The Egyptian pound, Saudi riyal, Kuwaiti, Bahraini and Jordanian dinar, UAE dirham, Omani and Qatari riyal come from the Central Bank of Egypt, or from open.er-api.com when its page cannot be read.
