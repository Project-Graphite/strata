import { lazy, Suspense, useState } from 'react';
import { useSearchParams } from 'react-router';
import { ActionsMenu, AddButton, Button, ButtonLink, Card, ConfirmDialog, Empty, FilterChip, formatDay, FormDialog, ListRow, LoadError, Meter, Placeholder, Skeleton, Stat, StatGrid, tagColors, TextButton, TextField, Toggle } from '../../../ui';
import { dayKey, shiftMonth } from '../../agenda/agenda';
import { useAuth } from '../../../shared/session/auth';
import { AccountBalance, Amount } from '../components/Amount';
import { Section } from '../../../shared/components/Page';
import { PeriodNav } from '../../../shared/components/PeriodNav';
import { AddButtonSkeleton, AmountRowsSkeleton, ButtonSkeleton, IconButtonSkeleton, rowsOf, SkeletonLine, StatsSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';
import { SpendingFirstRunSkeleton, SpendingFrame } from '../components/SpendingFrame';
import {
  accountKindOptions,
  categoryName,
  expenseCategories,
  spendingHref,
  spendingLive,
  useCategories,
  type CapturedMessage,
  type Expense,
  type MoneyAccount,
  type Pace,
  type SpendingCategory,
  type SpendingMonth,
  type SpendingPlan,
} from '../spending';
import { fromMinor, money, toMinor } from '../subscriptions';
import { capitalised, formatDate, formatMonth, formatRange } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { moneyAmount, required, useFormErrors } from '../../../shared/lib/validation';
import { CategoryChips } from '../components/CategoryChips';
import { MissingRates } from '../components/Stats';
import { MonthStartField } from '../components/MonthStartField';

const AccountEditor = lazy(() => import('../components/AccountEditor').then((module) => ({ default: module.AccountEditor })));
const CurrencyField = lazy(() => import('../../../shared/components/CurrencyField').then((module) => ({ default: module.CurrencyField })));
const HomeCurrencyAsk = lazy(() => import('../components/HomeCurrencyAsk').then((module) => ({ default: module.HomeCurrencyAsk })));
const ExpenseEditor = lazy(() => import('../components/ExpenseEditor').then((module) => ({ default: module.ExpenseEditor })));

const recentCount = 5;
const chartedCount = 7;
const emptyOverview = { title: 'No transactions yet', hint: 'Add an expense, import a statement or connect your phone to see where your money goes each month.' };
const emptyAccounts = { title: 'No accounts yet', hint: 'Add your bank accounts, cards and wallets under Accounts to follow their balances here.' };
const emptyCategories = { title: 'Nothing spent this month', hint: 'Spending shows here by category as you add it.' };
const emptyRecent = { title: 'No transactions this month', hint: 'The latest ones you add show here.' };

const shownCategories = (month: SpendingMonth) => month.categories.filter((row) => row.spentMinor !== 0 || (month.budgetsEnabled && row.budgetMinor !== null)).sort((a, b) => b.spentMinor - a.spentMinor);

export function SpendingPage() {
  const auth = useAuth();
  const action = useAction();
  const [params, setParams] = useSearchParams();
  const month = /^\d{4}-\d{2}$/.test(params.get('month') ?? '') ? params.get('month')! : null;
  const summary = useResource<SpendingMonth>(`/me/spending${month ? `?month=${month}` : ''}`, true, spendingLive);
  const accounts = useResource<MoneyAccount[]>(`/me/accounts`, true, spendingLive);
  const captures = useResource<CapturedMessage[]>(`/me/captures`, true, spendingLive);
  const categories = useCategories();
  const [dialog, setDialog] = useState<
    | 'plan'
    | { budget: string | null }
    | { expense: Expense }
    | { capture: CapturedMessage; report?: boolean }
    | { accountFor: CapturedMessage }
    | { ignoreAlways: CapturedMessage; by: IgnoreBy }
    | { deleteBudget: string }
  >();
  const shown = summary.data;
  const currency = shown?.currency ?? 'EGP';
  const period = shown ? `from=${shown.from}&until=${shown.until}` : '';
  const budgeted = Boolean(shown?.budgetsEnabled && shown.budgetMinor !== null);
  const openAccounts = accounts.data?.filter((account) => !account.archivedAt);
  const accountName = (id: string | null) => accounts.data?.find((account) => account.id === id)?.name;
  const waiting = [...(captures.data ?? [])].sort((a, b) => steps.indexOf(stepOf(a, openAccounts)) - steps.indexOf(stepOf(b, openAccounts)));
  const ready = waiting.filter((message) => stepOf(message, openAccounts) === 'save').length;
  const firstRun = !month && accounts.data?.length === 0 && captures.data?.length === 0 && shown?.expenses.length === 0 && shown.committedMinor === 0;
  const shape = useRememberedShape(
    'spending',
    shown &&
      openAccounts && [
        1 + (budgeted ? 1 : 0) + (budgeted && shown.safeDailyMinor !== null ? 1 : 0) + (shown.upcomingMinor > 0 ? 1 : 0) + (!budgeted && shown.receivedMinor > 0 ? 1 : 0),
        captures.data?.length ?? 0,
        Math.min(shownCategories(shown).length, chartedCount),
        shown.budgetsEnabled ? shownCategories(shown).slice(0, chartedCount).filter((row) => row.budgetMinor !== null).length : 0,
        openAccounts.length,
        Math.min(shown.expenses.length, recentCount + 1),
        firstRun ? 1 : 0,
      ],
    [2, 0, 4, 0, 1, recentCount, 0],
  );
  const reload = () => {
    summary.reload();
    accounts.reload();
    captures.reload();
  };
  const save = (message: CapturedMessage, accountId?: string) =>
    void action.run(async () => {
      await auth.request(`/captures/${message.id}/record`, { method: 'POST', body: JSON.stringify({ ...detailsOf(message), ...(accountId ? { accountId, remember: true } : {}) }) });
      reload();
      return `Saved ${nameOf(message)}.`;
    }, 'Could not save the transaction');

  return (
    <SpendingFrame
      accounts={accounts.data}
      categories={categories.data}
      currency={currency}
      empty={firstRun ? emptyOverview : undefined}
      onChanged={() => {
        categories.reload();
        reload();
      }}
      tab="overview"
      toolbar={
        <PeriodNav
          disabled={!shown}
          onShift={(step) => setParams((current) => ({ ...Object.fromEntries(current), month: shiftMonth(shown!.month, step) }))}
          title={
            !shown ? (
              <SkeletonLine width="w-28" />
            ) : shown.plan.startDay === 1 ? (
              formatMonth(shown.month)
            ) : (
              formatRange(shown.from, shown.until)
            )
          }
          unit="month"
        />
      }
    >
      {accounts.data?.length === 0 && shown?.plan.budgetMinor === null && shown.budgets.length === 0 && (
        <Suspense fallback={null}>
          <HomeCurrencyAsk onSaved={reload} />
        </Suspense>
      )}
      {summary.error ? (
        <LoadError error={summary.error} onRetry={summary.reload} />
      ) : !shown || (!accounts.data && !accounts.error) ? (
        <Placeholder className="grid gap-8" label="Adding up the month">
          <SpendingSkeleton shape={shape} />
        </Placeholder>
      ) : firstRun ? null : (
        <>
          <StatGrid>
            <Stat
              detail={budgeted && shown.receivedMinor > 0 && `${money(shown.receivedMinor, currency)} received`}
              label="Spent"
              value={<Amount currency={currency} minor={shown.spentMinor} tween />}
            />
            {budgeted && (
              <Stat
                detail={`of ${money(shown.budgetMinor!, currency)}${shown.carriedMinor ? `, ${money(shown.carriedMinor, currency)} carried over` : ''}`}
                label="Left to spend"
                meter={<Meter label="Total budget used" value={shown.budgetMinor ? shown.spentMinor / shown.budgetMinor : 1} />}
                value={
                  shown.spentMinor > shown.budgetMinor! ? (
                    <Amount currency={currency} danger minor={shown.spentMinor - shown.budgetMinor!} tween>
                      {' over'}
                    </Amount>
                  ) : (
                    <Amount currency={currency} minor={shown.budgetMinor! - shown.spentMinor} tween />
                  )
                }
              />
            )}
            {budgeted && shown.safeDailyMinor !== null && (
              <Stat
                detail={shown.pace && <PaceText budgetMinor={shown.budgetMinor!} pace={shown.pace} spentMinor={shown.spentMinor} />}
                label="Safe to spend today"
                value={<Amount currency={currency} minor={shown.safeDailyMinor} tween />}
              />
            )}
            {!budgeted && shown.receivedMinor > 0 && <Stat label="Received" value={<Amount currency={currency} minor={shown.receivedMinor} tween />} />}
            {shown.upcomingMinor > 0 && <Stat detail="Subscriptions and instalments this month" label="Still to pay" value={<Amount currency={currency} minor={shown.upcomingMinor} tween />} />}
          </StatGrid>
          <MissingRates currencies={shown.missing} />

          {captures.error && (
            <Section title="To confirm">
              <LoadError compact error={captures.error} onRetry={captures.reload} />
            </Section>
          )}

          {waiting.length > 0 && (
            <Section
              action={
                ready > 1 && (
                  <Button
                    disabled={action.busy}
                    icon="check"
                    label={ready === waiting.length ? 'Save all' : `Save ${ready}`}
                    onClick={() =>
                      void action.run(async () => {
                        const { recorded } = await auth.request<{ recorded: number }>(`/me/captures/record`, { method: 'POST' });
                        reload();
                        return `Saved ${recorded} ${recorded === 1 ? 'transaction' : 'transactions'}.`;
                      }, 'Could not save them')
                    }
                  />
                )
              }
              title={`${waiting.length} to confirm`}
            >
              <ul className="m-0 grid list-none items-start gap-3 p-0 md:grid-cols-2">
                {waiting.map((message) => (
                  <ReviewCard
                    accountName={accountName}
                    accounts={openAccounts ?? []}
                    busy={action.busy}
                    key={message.id}
                    message={message}
                    onEdit={(report) => setDialog({ capture: message, report })}
                    onIgnore={(by) =>
                      by
                        ? setDialog({ ignoreAlways: message, by })
                        : void action.run(async () => {
                            await auth.request(`/captures/${message.id}/ignore`, { method: 'POST' });
                            captures.mutate((current) => current.filter((listed) => listed.id !== message.id));
                            return `Ignored the message from ${nameOf(message)}.`;
                          }, 'Could not ignore the message')
                    }
                    onNewAccount={() => setDialog({ accountFor: message })}
                    onSave={(accountId) => save(message, accountId)}
                  />
                ))}
              </ul>
            </Section>
          )}

          <Section
            action={
              shown.budgetsEnabled && (
                <span className="flex items-center gap-2">
                  <ActionsMenu items={[{ label: 'Budget settings', onSelect: () => setDialog('plan') }]} name="budgets" />
                  <AddButton label="New budget" onClick={() => setDialog({ budget: null })} />
                </span>
              )
            }
            title="By category"
          >
            {shownCategories(shown).length === 0 ? (
              <Empty level={3} title={emptyCategories.title}>
                {emptyCategories.hint}
              </Empty>
            ) : (
              <CategoryList
                categories={categories.data ?? []}
                month={shown}
                onDelete={(category) => setDialog({ deleteBudget: category })}
                onEdit={(category) => setDialog({ budget: category })}
                period={period}
              />
            )}
          </Section>

          <Section action={Boolean(openAccounts?.length) && <ButtonLink label="Show all" to={spendingHref('accounts', params)} />} title="Accounts">
            {accounts.error ? (
              <LoadError compact error={accounts.error} onRetry={accounts.reload} />
            ) : !openAccounts?.length ? (
              <Empty level={3} title={emptyAccounts.title}>
                {emptyAccounts.hint}
              </Empty>
            ) : (
              <ul className="panel-rows">
                {openAccounts.map((account) => (
                  <ListRow
                    href={`${spendingHref('transactions')}?account=${account.id}`}
                    key={account.id}
                    meta={accountKindOptions.find((option) => option.value === account.kind)?.label}
                    title={account.name}
                    trail={<AccountBalance account={account} />}
                  />
                ))}
              </ul>
            )}
          </Section>

          <Section action={shown.expenses.length > recentCount && <ButtonLink label={`Show all ${shown.expenses.length}`} to={`${spendingHref('transactions')}?${period}`} />} title="Latest">
            {shown.expenses.length === 0 ? (
              <Empty level={3} title={emptyRecent.title}>
                {emptyRecent.hint}
              </Empty>
            ) : (
              <ul className="panel-rows">
                {shown.expenses.slice(0, recentCount).map((expense) => (
                  <ListRow
                    key={expense.id}
                    meta={capitalised([
                      formatDate(expense.spentOn),
                      ...(expense.direction === 'transfer'
                        ? [`${accountName(expense.accountId) ?? 'Removed account'} → ${accountName(expense.toAccountId) ?? 'Removed account'}`]
                        : [`${categoryName(expense.category)}${expense.direction === 'refund' ? ' refund' : ''}`, accountName(expense.accountId)]),
                    ]
                      .filter(Boolean)
                      .join(' · '))}
                    onClick={() => setDialog({ expense })}
                    title={expense.title}
                    trail={<Amount currency={expense.currency} direction={expense.direction} minor={expense.amountMinor} />}
                  />
                ))}
              </ul>
            )}
          </Section>
        </>
      )}

      <Suspense fallback={null}>
        {typeof dialog === 'object' && 'expense' in dialog && (
          <ExpenseEditor accounts={accounts.data ?? []} currency={currency} expense={dialog.expense} onClose={() => setDialog(undefined)} onRestored={reload} onSaved={reload} onTrashed={reload} />
        )}
        {typeof dialog === 'object' && 'capture' in dialog && (
          <ExpenseEditor accounts={accounts.data ?? []} capture={dialog.capture} currency={currency} onClose={() => setDialog(undefined)} onSaved={reload} reportParsing={dialog.report} />
        )}
        {typeof dialog === 'object' && 'accountFor' in dialog && (
          <AccountEditor
            accounts={accounts.data ?? []}
            currency={dialog.accountFor.suggestion.currency ?? currency}
            onClose={() => setDialog(undefined)}
            onSaved={(account) => save(dialog.accountFor, account.id)}
            seen={{ sender: dialog.accountFor.sender, cardDigits: dialog.accountFor.suggestion.cardDigits }}
          />
        )}
        {shown && typeof dialog === 'object' && 'budget' in dialog && (
          <BudgetDialog categories={expenseCategories(categories.data)} category={dialog.budget} currency={currency} onClose={() => setDialog(undefined)} onSaved={() => summary.reload()} summary={shown} />
        )}
        {shown && dialog === 'plan' && <PlanDialog currency={currency} onClose={() => setDialog(undefined)} onSaved={() => summary.reload()} plan={shown.plan} />}
      </Suspense>
      {typeof dialog === 'object' && 'ignoreAlways' in dialog && (
        <ConfirmDialog
          busyLabel="Ignoring…"
          confirmLabel="Always ignore"
          errorFallback={`Could not ignore the ${dialog.by}`}
          onClose={() => setDialog(undefined)}
          onConfirm={async () => {
            await auth.request(`/captures/${dialog.ignoreAlways.id}/ignore`, { method: 'POST', body: JSON.stringify({ always: dialog.by }) });
            reload();
            action.report(`Future messages matching ${ignoredName(dialog)} will be ignored.`);
          }}
          title={`Always ignore ${ignoredName(dialog)}?`}
          tone="danger"
        >
          Strata will ignore this and future messages {dialog.by === 'merchant' ? 'naming' : 'from'} {ignoredName(dialog)}. Delete the rule in Message rules to stop ignoring them.
        </ConfirmDialog>
      )}
      {typeof dialog === 'object' && 'deleteBudget' in dialog && (
        <ConfirmDialog
          busyLabel="Deleting…"
          confirmLabel="Delete budget"
          errorFallback="Could not delete the budget"
          onClose={() => setDialog(undefined)}
          onConfirm={async () => {
            await auth.request(`/me/budgets/${encodeURIComponent(dialog.deleteBudget)}`, { method: 'DELETE' });
            summary.reload();
            action.report(`Deleted the ${categoryName(dialog.deleteBudget).toLowerCase()} budget.`);
          }}
          title={`Delete the ${categoryName(dialog.deleteBudget).toLowerCase()} budget?`}
          tone="danger"
        >
          Spending in this category is still tracked, without a limit.
        </ConfirmDialog>
      )}
    </SpendingFrame>
  );
}

type IgnoreBy = 'sender' | 'merchant' | 'card';

const ignoredName = ({ ignoreAlways, by }: { ignoreAlways: CapturedMessage; by: IgnoreBy }) =>
  by === 'sender' ? ignoreAlways.sender : by === 'card' ? `card •••• ${ignoreAlways.suggestion.cardDigits}` : ignoreAlways.suggestion.merchant;

const nameOf = ({ sender, suggestion }: CapturedMessage) => suggestion.title ?? suggestion.merchant ?? sender;

function detailsOf(message: CapturedMessage) {
  const { accountId, amountMinor, cardDigits, category, currency, direction, merchant, occurredOn, paymentLabel, transfer } = message.suggestion;
  if (amountMinor === null || !currency || !direction) return null;
  const read = { title: nameOf(message), amountMinor, currency, spentOn: occurredOn ?? dayKey(new Date(message.receivedAt)), merchant };
  return transfer
    ? { ...read, direction: 'transfer', accountId: transfer.fromAccountId, toAccountId: transfer.toAccountId, remember: true }
    : { ...read, direction, category: category ?? 'other', accountId, cardDigits, ...(paymentLabel ? { paymentLabel } : {}) };
}

const steps = ['save', 'place', 'fill'] as const;

function stepOf(message: CapturedMessage, accounts: MoneyAccount[] = []) {
  const details = detailsOf(message);
  return !details ? 'fill' : details.accountId || !accounts.length ? 'save' : 'place';
}

function ReviewCard({
  accountName,
  accounts,
  busy,
  message,
  onEdit,
  onIgnore,
  onNewAccount,
  onSave,
}: {
  accountName: (id: string | null) => string | undefined;
  accounts: MoneyAccount[];
  busy: boolean;
  message: CapturedMessage;
  onEdit: (report: boolean) => void;
  onIgnore: (by?: IgnoreBy) => void;
  onNewAccount: () => void;
  onSave: (accountId?: string) => void;
}) {
  const suggested = message.suggestion;
  const name = nameOf(message);
  const step = stepOf(message, accounts);

  return (
    <Card as="li" className="gap-3" padding="sm">
      <div className="flex items-start justify-between gap-3">
        <div className="grid min-w-0 gap-0.5">
          <p className="m-0 truncate text-body text-ink" dir="auto">
            {name}
          </p>
          <p className="m-0 text-small text-muted">
            {capitalised([
              formatDate(suggested.occurredOn ?? dayKey(new Date(message.receivedAt))),
              ...(suggested.transfer
                ? [`Moved from ${accountName(suggested.transfer.fromAccountId) ?? 'a removed account'} to ${accountName(suggested.transfer.toAccountId) ?? 'a removed account'}?`]
                : [accountName(suggested.accountId) ?? (suggested.cardDigits && `Card •••• ${suggested.cardDigits}`), suggested.direction !== 'received' && categoryName(suggested.category ?? 'other')]),
            ]
              .filter(Boolean)
              .join(' · '))}
          </p>
        </div>
        {suggested.amountMinor !== null && suggested.currency ? (
          <span className="text-h3">
            <Amount currency={suggested.currency} direction={suggested.direction} minor={suggested.amountMinor} />
          </span>
        ) : (
          <span className="shrink-0 text-small text-muted">No amount</span>
        )}
      </div>
      {step !== 'save' && (
        <p className="quoted-text" dir="auto">
          {message.text}
        </p>
      )}
      {step === 'place' && (
        <div className="grid gap-2">
          <p className="m-0 text-small text-ink">{suggested.direction === 'received' ? 'Which account did it go to?' : 'Which account paid?'}</p>
          <div className="flex flex-wrap gap-2">
            {accounts.map((account) => (
              <FilterChip active={false} key={account.id} label={account.name} onClick={() => !busy && onSave(account.id)} />
            ))}
            <FilterChip active={false} label="New account…" onClick={onNewAccount} />
          </div>
        </div>
      )}
      <div className="flex flex-wrap items-center gap-2">
        {step === 'save' ? <Button disabled={busy} label="Save" onClick={() => onSave()} primary /> : step === 'fill' && <Button label="Fill in" onClick={() => onEdit(false)} primary />}
        <Button disabled={busy} label="Ignore" onClick={() => onIgnore()} />
        <span className="ms-auto">
          <ActionsMenu
            items={[
              [
                { label: 'Edit before saving', onSelect: () => onEdit(false) },
                { label: 'Report an error', onSelect: () => onEdit(true) },
              ],
              [
                ...(suggested.merchant ? [{ label: `Always ignore ${suggested.merchant}`, onSelect: () => onIgnore('merchant') }] : []),
                ...(suggested.cardDigits ? [{ label: `Always ignore card •••• ${suggested.cardDigits}`, onSelect: () => onIgnore('card') }] : []),
                { label: `Always ignore ${message.sender}`, onSelect: () => onIgnore('sender') },
              ],
            ]}
            name={name}
          />
        </span>
      </div>
    </Card>
  );
}

function SpendingSkeleton({ shape: [stats = 0, reviewCards = 0, categoryRows = 0, budgetRows = 0, accountRows = 0, recentRows = 0, firstRun = 0] }: { shape: number[] }) {
  if (firstRun) return <SpendingFirstRunSkeleton empty={emptyOverview} />;
  return (
    <>
      <StatsSkeleton count={stats} />
      {reviewCards > 0 && (
        <Section action={reviewCards > 1 && <ButtonSkeleton width="w-20" />} title={`${reviewCards} to confirm`}>
          <ul aria-hidden="true" className="m-0 grid list-none gap-3 p-0 md:grid-cols-2">
            {rowsOf(reviewCards).map((row) => (
              <Card as="li" className="gap-3" key={row} padding="sm">
                <div className="flex items-start justify-between gap-3">
                  <div className="grid gap-0.5">
                    <SkeletonLine width="w-40" />
                    <SkeletonLine className="text-small" width="w-48 max-w-full" />
                  </div>
                  <SkeletonLine className="text-h3" width="w-20" />
                </div>
                <div className="flex gap-2">
                  <ButtonSkeleton width="w-14" />
                  <ButtonSkeleton width="w-16" />
                </div>
              </Card>
            ))}
          </ul>
        </Section>
      )}
      <Section
        action={
          <span className="flex items-center gap-2">
            <IconButtonSkeleton />
            <AddButtonSkeleton />
          </span>
        }
        title="By category"
      >
        {categoryRows ? (
          <div className="grid gap-4">
            <Skeleton className="h-4 rounded-field" />
            <AmountRowsSkeleton metered={budgetRows} rows={categoryRows} />
          </div>
        ) : (
          <Empty loading title={emptyCategories.title}>
            {emptyCategories.hint}
          </Empty>
        )}
      </Section>
      <Section action={accountRows > 0 && <ButtonSkeleton width="w-20" />} title="Accounts">
        {accountRows ? (
          <AmountRowsSkeleton rows={accountRows} />
        ) : (
          <Empty loading title={emptyAccounts.title}>
            {emptyAccounts.hint}
          </Empty>
        )}
      </Section>
      <Section action={recentRows > recentCount && <ButtonSkeleton width="w-20" />} title="Latest">
        {recentRows ? (
          <AmountRowsSkeleton rows={Math.min(recentRows, recentCount)} />
        ) : (
          <Empty loading title={emptyRecent.title}>
            {emptyRecent.hint}
          </Empty>
        )}
      </Section>
    </>
  );
}

function CategoryList({
  categories,
  month,
  onDelete,
  onEdit,
  period,
}: {
  categories: SpendingCategory[];
  month: SpendingMonth;
  onDelete: (category: string) => void;
  onEdit: (category: string) => void;
  period: string;
}) {
  const [all, setAll] = useState(false);
  const { budgetsEnabled, currency } = month;
  const rows = shownCategories(month);
  const spent = rows.filter((row) => row.spentMinor > 0);
  const total = spent.reduce((sum, row) => sum + row.spentMinor, 0);
  const charted = spent.slice(0, chartedCount);
  const rest = spent.slice(chartedCount);
  const taken = new Set<string>(rest.length ? ['gray'] : []);
  const colours = new Map(
    categories
      .filter((known) => charted.some((row) => row.category === known.name))
      .map((known) => {
        const colour = taken.has(known.colour) ? (tagColors.find((free) => !taken.has(free)) ?? known.colour) : known.colour;
        taken.add(colour);
        return [known.name, colour];
      }),
  );
  const colourOf = (category: string) => colours.get(category) ?? 'gray';
  const parts = [
    ...charted.map((row) => ({ key: row.category, label: categoryName(row.category), colour: colourOf(row.category), spentMinor: row.spentMinor })),
    ...(rest.length ? [{ key: 'rest', label: `${rest.length} more`, colour: 'gray', spentMinor: rest.reduce((sum, row) => sum + row.spentMinor, 0) }] : []),
  ];
  const share = (minor: number) => `${Math.round((minor / total) * 100)}%`;
  const limitText = ({ budgetMinor, carriedMinor, pace, spentMinor }: SpendingMonth['categories'][number]) =>
    [
      spentMinor > budgetMinor! ? `${money(spentMinor - budgetMinor!, currency)} over ${money(budgetMinor!, currency)}` : `${money(budgetMinor! - spentMinor, currency)} left of ${money(budgetMinor!, currency)}`,
      pace?.overOn && spentMinor <= budgetMinor! && paceText(pace, false),
      carriedMinor !== 0 && `${money(carriedMinor, currency)} carried over`,
    ]
      .filter(Boolean)
      .join(' · ');

  return (
    <div className="grid gap-4">
      {total > 0 && (
        <div aria-hidden="true" className="flex h-4 gap-0.5 overflow-hidden rounded-field">
          {parts.map((part) => (
            <span
              className={`tag-${part.colour} min-w-1`}
              key={part.key}
              style={{ flex: `${part.spentMinor} 1 0%`, background: 'var(--tag-color)' }}
              title={`${part.label}: ${money(part.spentMinor, currency)} (${share(part.spentMinor)})`}
            />
          ))}
        </div>
      )}
      <ul className="panel-rows">
        {(all ? rows : rows.slice(0, chartedCount)).map((row) => {
          const name = categoryName(row.category);
          const limited = budgetsEnabled && row.budgetMinor !== null;
          return (
            <ListRow
              className="[&_.list-row-meta]:whitespace-normal"
              href={`${spendingHref('transactions')}?${period}&category=${encodeURIComponent(row.category)}`}
              key={row.category}
              lead={<span aria-hidden="true" className={`swatch-dot tag-${colourOf(row.category)}`} />}
              meta={limited ? limitText(row) : row.spentMinor > 0 ? `${share(row.spentMinor)} of spending` : 'Refunds only'}
              title={name}
              trail={
                <>
                  <Amount currency={currency} danger={limited && row.spentMinor > row.budgetMinor!} minor={row.spentMinor} />
                  {budgetsEnabled && (
                    <ActionsMenu
                      items={limited ? [[{ label: 'Edit budget', onSelect: () => onEdit(row.category) }], [{ label: 'Delete budget', onSelect: () => onDelete(row.category) }]] : [{ label: 'Set a budget', onSelect: () => onEdit(row.category) }]}
                      name={name}
                    />
                  )}
                </>
              }
            >
              {limited && <Meter label={`${name} budget used`} value={row.budgetMinor ? row.spentMinor / row.budgetMinor : 1} />}
            </ListRow>
          );
        })}
      </ul>
      {rows.length > chartedCount && (
        <div>
          <TextButton label={all ? 'Show fewer' : `Show ${rows.length - chartedCount} more`} onClick={() => setAll(!all)} />
        </div>
      )}
    </div>
  );
}

const paceText = (pace: Pace, overspent: boolean) =>
  pace.overOn === null ? 'On track' : overspent ? 'Over budget' : `Over by ${formatDay(pace.overOn, { day: 'numeric', month: 'short' })} at this pace`;

function PaceText({ budgetMinor, pace, spentMinor }: { budgetMinor: number; pace: Pace; spentMinor: number }) {
  return <span className={pace.overOn ? 'text-danger' : undefined}>{paceText(pace, spentMinor > budgetMinor)}</span>;
}

function BudgetDialog({
  categories,
  category,
  currency,
  onClose,
  onSaved,
  summary,
}: {
  categories: SpendingCategory[];
  category: string | null;
  currency: string;
  onClose: () => void;
  onSaved: () => void;
  summary: SpendingMonth;
}) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const [chosen, setChosen] = useState(category ?? categories[0]?.name ?? 'other');
  const existing = summary.budgets.find((budget) => budget.category === chosen);
  const [chosenCurrency, setChosenCurrency] = useState(existing?.currency ?? currency);

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel={category ? 'Saving…' : 'Adding…'}
      onClose={onClose}
      onSubmit={(target) => {
        if (!form.check(target, { amount: [required('Enter the monthly amount.'), moneyAmount] })) return;
        const amountMinor = toMinor(String(new FormData(target).get('amount')).trim(), chosenCurrency);
        void saving
          .run(async () => {
            await auth.request(`/me/budgets/${encodeURIComponent(chosen)}`, { method: 'PUT', body: JSON.stringify({ amountMinor, currency: chosenCurrency }) });
            onSaved();
            return `${existing ? 'Saved' : 'Added'} the ${categoryName(chosen).toLowerCase()} budget.`;
          }, 'Could not save the budget')
          .then((done) => done && onClose());
      }}
      submitLabel={existing ? 'Save changes' : 'Add budget'}
      title={existing ? 'Edit budget' : 'New budget'}
    >
      {!category && (
        <CategoryChips
          categories={categories}
          onChange={(next) => {
            setChosen(next);
            setChosenCurrency(summary.budgets.find((budget) => budget.category === next)?.currency ?? currency);
          }}
          value={chosen}
        />
      )}
      <div className="grid gap-4 sm:grid-cols-2">
        <TextField
          autoFocus
          defaultValue={existing ? fromMinor(existing.amountMinor, existing.currency) : ''}
          inputMode="decimal"
          key={chosen}
          label={category ? `${categoryName(category)} monthly budget` : 'Monthly budget'}
          {...form.field('amount')}
        />
        <CurrencyField onChange={setChosenCurrency} value={chosenCurrency} />
      </div>
    </FormDialog>
  );
}

function PlanDialog({ currency, onClose, onSaved, plan }: { currency: string; onClose: () => void; onSaved: () => void; plan: SpendingPlan }) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const [chosenCurrency, setChosenCurrency] = useState(plan.currency ?? currency);
  const [rollover, setRollover] = useState(plan.rollover);

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel="Saving…"
      onClose={onClose}
      onSubmit={(target) => {
        if (!form.check(target, { budget: [(value) => (value.trim() ? moneyAmount(value) : undefined)] })) return;
        const values = new FormData(target);
        const budget = String(values.get('budget')).trim();
        const startDay = Number(values.get('startDay'));
        if (!startDay) return;
        const body = {
          budgetMinor: budget ? toMinor(budget, chosenCurrency) : null,
          currency: budget ? chosenCurrency : null,
          startDay,
          rollover,
        };
        void saving
          .run(async () => {
            await auth.request(`/me/spending-plan`, { method: 'PUT', body: JSON.stringify(body) });
            onSaved();
            return 'Saved the budget settings.';
          }, 'Could not save the budget settings')
          .then((done) => done && onClose());
      }}
      submitLabel="Save changes"
      title="Budget settings"
    >
      <div className="grid gap-4 sm:grid-cols-2">
        <TextField
          autoFocus
          defaultValue={plan.budgetMinor === null || !plan.currency ? '' : fromMinor(plan.budgetMinor, plan.currency)}
          inputMode="decimal"
          label="Monthly budget (optional)"
          {...form.field('budget')}
        />
        <CurrencyField onChange={setChosenCurrency} value={chosenCurrency} />
      </div>
      <MonthStartField defaultValue={plan.startDay} name="startDay" />
      <Toggle checked={rollover} label="Roll over unused budget to next month" onChange={setRollover} />
    </FormDialog>
  );
}
