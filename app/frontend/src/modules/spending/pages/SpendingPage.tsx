import { Fragment, lazy, Suspense, useState } from 'react';
import { useSearchParams } from 'react-router';
import { ActionsMenu, AddButton, ButtonLink, Card, ConfirmDialog, Empty, formatDay, FormDialog, Icon, IconButton, ListRow, LoadError, Meter, Placeholder, Skeleton, Stat, StatGrid, tagColors, TextButton, TextField, TextLink, Toggle } from '../../../ui';
import { dayKey, shiftMonth } from '../../agenda/agenda';
import { useAuth } from '../../../shared/session/auth';
import { AccountBalance, Amount } from '../components/Amount';
import { Section } from '../../../shared/components/Page';
import { PeriodNav } from '../../../shared/components/PeriodNav';
import { AddButtonSkeleton, AmountRowsSkeleton, ButtonSkeleton, IconButtonSkeleton, rowsOf, SkeletonLine, useRememberedShape } from '../../../shared/components/Skeletons';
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
import { formatDate, formatMonth, formatRange } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { moneyAmount, required, useFormErrors } from '../../../shared/lib/validation';
import { CategoryChips } from '../components/CategoryChips';
import { MissingRates } from '../components/Stats';
import { MonthStartField } from '../components/MonthStartField';

const CurrencyField = lazy(() => import('../../../shared/components/CurrencyField').then((module) => ({ default: module.CurrencyField })));
const HomeCurrencyAsk = lazy(() => import('../components/HomeCurrencyAsk').then((module) => ({ default: module.HomeCurrencyAsk })));
const ExpenseEditor = lazy(() => import('../components/ExpenseEditor').then((module) => ({ default: module.ExpenseEditor })));

const recentCount = 5;
const chartedCount = 7;
const drilledCount = 5;
const emptyOverview = { title: 'No transactions yet', hint: 'Add an expense, import a statement or connect your phone to see where your money goes each month.' };
const emptyBudgets = { title: 'No budgets yet', hint: 'Budgets are optional. Give a category or the whole month a limit to see what’s left and what you can spend each day.' };
const emptyCategoryBudgets = { title: 'No category budgets yet', hint: 'Give a category its own limit to follow it apart from the whole month.' };
const emptyAccounts = { title: 'No accounts yet', hint: 'Add your bank accounts, cards and wallets under Accounts to follow their balances here.' };
const emptyCategories = { title: 'Nothing spent this month', hint: 'Spending shows here by category as you add it.' };
const emptyRecent = { title: 'No transactions this month', hint: 'The latest ones you add show here.' };

export function SpendingPage({ tab }: { tab: 'overview' | 'budgets' }) {
  const auth = useAuth();
  const action = useAction();
  const [params, setParams] = useSearchParams();
  const month = /^\d{4}-\d{2}$/.test(params.get('month') ?? '') ? params.get('month')! : null;
  const summary = useResource<SpendingMonth>(`/me/spending${month ? `?month=${month}` : ''}`, true, spendingLive);
  const accounts = useResource<MoneyAccount[]>(`/me/accounts`, true, spendingLive);
  const captures = useResource<CapturedMessage[]>(tab === 'overview' ? `/me/captures` : null, true, spendingLive);
  const categories = useCategories();
  const colourOf = (category: string) => categories.data?.find((known) => known.name === category)?.colour ?? 'gray';
  const [dialog, setDialog] = useState<
    | 'plan'
    | { budget: string | null }
    | { expense: Expense }
    | { capture: CapturedMessage; report?: boolean }
    | { ignoreAlways: CapturedMessage; by: IgnoreBy }
    | { deleteBudget: string }
  >();
  const [opened, setOpened] = useState<string[]>([]);
  const toggleMessage = (id: string) => setOpened((current) => (current.includes(id) ? current.filter((shown) => shown !== id) : [...current, id]));
  const shown = summary.data;
  const currency = shown?.currency ?? 'EGP';
  const period = shown ? `from=${shown.from}&until=${shown.until}` : '';
  const budgeted = Boolean(shown?.budgetsEnabled && shown.budgetMinor !== null);
  const openAccounts = accounts.data?.filter((account) => !account.archivedAt);
  const accountName = (id: string | null) => accounts.data?.find((account) => account.id === id)?.name;
  const firstRun = tab === 'overview' && !month && accounts.data?.length === 0 && captures.data?.length === 0 && shown?.expenses.length === 0 && shown.committedMinor === 0;
  const shape = useRememberedShape(
    `spending-${tab}`,
    shown &&
      (tab === 'overview'
        ? openAccounts && [
            budgeted ? 1 : 0,
            captures.data?.length ?? 0,
            openAccounts.length,
            Math.min(shown.categories.filter((row) => row.spentMinor > 0).length, chartedCount + 1),
            Math.min(shown.expenses.length, recentCount + 1),
            firstRun ? 1 : 0,
          ]
        : [
            shown.budgets.length || shown.plan.budgetMinor !== null ? 1 : 0,
            shown.categories.filter((row) => row.budgetMinor !== null).length,
            !shown.budgetsEnabled || shown.budgetMinor === null ? 0 : 2 + (shown.pace ? 1 : 0) + (shown.safeDailyMinor === null ? 0 : 1),
            shown.budgetsEnabled ? shown.categories.filter((row) => row.budgetMinor === null && row.spentMinor !== 0).length : 0,
          ]),
    tab === 'overview' ? [0, 0, 1, 0, recentCount, 0] : [1, 3, 4, 0],
  );
  const reload = () => {
    summary.reload();
    accounts.reload();
    captures.reload();
  };
  const expenseRows = (expenses: Expense[]) => (
    <ul className="panel-rows">
      {expenses.map((expense) => (
        <ListRow
          key={expense.id}
          meta={[
            formatDate(expense.spentOn),
            expense.direction === 'transfer'
              ? `${accountName(expense.accountId) ?? 'Removed account'} → ${accountName(expense.toAccountId) ?? 'Removed account'}`
              : expense.direction === 'received'
                ? 'Income'
                : `${categoryName(expense.category)}${expense.direction === 'refund' ? ' refund' : ''}`,
            expense.direction !== 'transfer' && [accountName(expense.accountId), expense.cardDigits && `•••• ${expense.cardDigits}`].filter(Boolean).join(' '),
            expense.paymentLabel,
          ]
            .filter(Boolean)
            .join(' · ')}
          onClick={() => setDialog({ expense })}
          title={expense.title}
          trail={<Amount currency={expense.currency} direction={expense.direction} minor={expense.amountMinor} />}
        />
      ))}
    </ul>
  );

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
      tab={tab}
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
      ) : !shown || (tab === 'overview' && !accounts.data && !accounts.error) ? (
        <Placeholder className="grid gap-8" label="Adding up the month">
          <SpendingSkeleton shape={shape} tab={tab} />
        </Placeholder>
      ) : firstRun ? null : (
        <>
          {tab === 'overview' && (
            <StatGrid>
              <Stat
                detail={shown.receivedMinor > 0 && `${money(shown.receivedMinor, currency)} received`}
                label="Spent"
                value={<Amount currency={currency} minor={shown.spentMinor} tween />}
              />
              {budgeted && (
                <>
                  <Stat
                    label="Left to spend"
                    meter={<Meter label="Spent of the whole budget" value={shown.budgetMinor ? shown.spentMinor / shown.budgetMinor! : 1} />}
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
                  <Stat label="Safe to spend a day" value={shown.safeDailyMinor === null ? '—' : <Amount currency={currency} minor={shown.safeDailyMinor} tween />} />
                </>
              )}
              <Stat detail="Subscriptions renewing this month" label="Committed" value={<Amount currency={currency} minor={shown.committedMinor} tween />} />
            </StatGrid>
          )}
          <MissingRates currencies={shown.missing} />

          {tab === 'overview' && captures.error && (
            <Section title="To review">
              <LoadError compact error={captures.error} onRetry={captures.reload} />
            </Section>
          )}

          {tab === 'overview' && Boolean(captures.data?.length) && (
            <Section action={<span className="text-small text-muted tabular-nums">{captures.data!.length}</span>} title="To review">
              <ul className="m-0 grid list-none gap-3 p-0 md:grid-cols-2">
                {captures.data!.map((message) => (
                  <ReviewCard
                    accountName={accountName}
                   
                    key={message.id}
                    message={message}
                    onAdd={(ready) =>
                      void action.run(async () => {
                        await auth.request(`/captures/${message.id}/record`, { method: 'POST', body: JSON.stringify(ready) });
                        reload();
                        return `Added ${ready.title}.`;
                      }, 'Could not add the transaction')
                    }
                    onEdit={(report) => setDialog({ capture: message, report })}
                    onIgnore={(by) =>
                      by
                        ? setDialog({ ignoreAlways: message, by })
                        : void action.run(async () => {
                            await auth.request(`/captures/${message.id}/ignore`, { method: 'POST' });
                            captures.mutate((current) => current.filter((listed) => listed.id !== message.id));
                            return `Ignored the message from ${message.suggestion.title ?? message.suggestion.merchant ?? message.sender}.`;
                          }, 'Could not ignore the message')
                    }
                    opened={opened.includes(message.id)}
                    onToggleMessage={() => toggleMessage(message.id)}
                  />
                ))}
              </ul>
            </Section>
          )}

          {tab === 'overview' && (
            <Section action={Boolean(openAccounts?.length) && <ButtonLink label="Show all" to={spendingHref('accounts', params)} />} title="By account">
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
                      href={`/spending/transactions?account=${account.id}`}
                      key={account.id}
                      meta={accountKindOptions.find((option) => option.value === account.kind)?.label}
                      title={account.name}
                      trail={<AccountBalance account={account} />}
                    />
                  ))}
                </ul>
              )}
            </Section>
          )}

          {tab === 'overview' && (
            <Section title="By category">
              {shown.categories.some((row) => row.spentMinor > 0) ? (
                <CategoryChart categories={categories.data ?? []} currency={currency} period={period} rows={shown.categories} />
              ) : (
                <Empty level={3} title={emptyCategories.title}>
                  {emptyCategories.hint}
                </Empty>
              )}
            </Section>
          )}

          {tab === 'budgets' && !shown.budgetsEnabled && (
            <Empty title="Budgets are off">
              Turn them on in <TextLink href="/settings/preferences">Settings › Preferences</TextLink> to see what’s left this month and your pace.
            </Empty>
          )}

          {tab === 'budgets' && shown.budgetsEnabled && shown.budgetMinor !== null && (
            <StatGrid>
              <Stat
                detail={`of ${money(shown.budgetMinor, currency)}${shown.carriedMinor ? `, ${money(shown.carriedMinor, currency)} carried over` : ''}`}
                label="Spent"
                meter={<Meter label="Spent of the whole budget" value={shown.budgetMinor ? shown.spentMinor / shown.budgetMinor : 1} />}
                value={<Amount currency={currency} danger={shown.spentMinor > shown.budgetMinor} minor={shown.spentMinor} />}
              />
              <Stat
                detail={shown.upcomingMinor > 0 && `${money(shown.upcomingMinor, currency)} of subscriptions still to renew`}
                label="Left to spend"
                value={
                  shown.spentMinor > shown.budgetMinor ? (
                    <Amount currency={currency} danger minor={shown.spentMinor - shown.budgetMinor}>
                      {' over'}
                    </Amount>
                  ) : (
                    <Amount currency={currency} minor={shown.budgetMinor - shown.spentMinor} />
                  )
                }
              />
              {shown.pace && (
                <Stat
                  detail={`About ${money(shown.pace.projectedMinor, currency)} by ${formatDay(shown.until, { day: 'numeric', month: 'short' })}`}
                  label="Pace"
                  value={<PaceText pace={shown.pace} spentMinor={shown.spentMinor} budgetMinor={shown.budgetMinor} />}
                />
              )}
              {shown.safeDailyMinor !== null && <Stat label="Safe to spend a day" value={<Amount currency={currency} minor={shown.safeDailyMinor} />} />}
            </StatGrid>
          )}

          {tab === 'budgets' && shown.budgetsEnabled && (
            <Section
              action={
                (
                  <span className="flex items-center gap-2">
                    <ActionsMenu items={[{ label: 'Budget settings…', onSelect: () => setDialog('plan') }]} name="budgets" />
                    <AddButton label="New budget" onClick={() => setDialog({ budget: null })} />
                  </span>
                )
              }
              title="Budgets"
            >
              {!shown.budgets.length && shown.plan.budgetMinor === null ? (
                <Empty level={3} title={emptyBudgets.title}>
                  {emptyBudgets.hint}
                </Empty>
              ) : !shown.categories.some((row) => row.budgetMinor !== null) ? (
                <Empty level={3} title={emptyCategoryBudgets.title}>
                  {emptyCategoryBudgets.hint}
                </Empty>
              ) : (
                <CategoryRows
                  colourOf={colourOf}
                  currency={currency}
                  expenses={shown.expenses}
                  onDelete={(category) => setDialog({ deleteBudget: category })}
                  onEdit={(category) => setDialog({ budget: category })}
                  onExpense={(expense) => setDialog({ expense })}
                  period={period}
                  rows={shown.categories.filter((row) => row.budgetMinor !== null)}
                />
              )}
            </Section>
          )}

          {tab === 'budgets' && shown.budgetsEnabled && shown.categories.some((row) => row.budgetMinor === null && row.spentMinor !== 0) && (
            <Section title="Without a budget">
              <CategoryRows
                colourOf={colourOf}
                currency={currency}
                expenses={shown.expenses}
                onExpense={(expense) => setDialog({ expense })}
                period={period}
                rows={shown.categories.filter((row) => row.budgetMinor === null && row.spentMinor !== 0)}
              />
            </Section>
          )}

          {tab === 'overview' && (
            <Section action={shown.expenses.length > recentCount && <ButtonLink label={`Show all ${shown.expenses.length}`} to={`${spendingHref('transactions')}?${period}`} />} title="Recent">
              {shown.expenses.length === 0 ? (
                <Empty level={3} title={emptyRecent.title}>
                  {emptyRecent.hint}
                </Empty>
              ) : (
                expenseRows(shown.expenses.slice(0, recentCount))
              )}
            </Section>
          )}

        </>
      )}

      <Suspense fallback={null}>
        {typeof dialog === 'object' && 'expense' in dialog && (
          <ExpenseEditor
            accounts={accounts.data ?? []}
            currency={currency}
            expense={dialog.expense}
            onClose={() => setDialog(undefined)}
            onRestored={reload}
            onSaved={reload}
            onTrashed={reload}
           
          />
        )}

        {typeof dialog === 'object' && 'capture' in dialog && (
          <ExpenseEditor
            accounts={accounts.data ?? []}
            capture={dialog.capture}
            currency={currency}
            onClose={() => setDialog(undefined)}
            onSaved={reload}
            reportParsing={dialog.report}
           
          />
        )}
        {shown && typeof dialog === 'object' && 'budget' in dialog && (
          <BudgetDialog
            categories={expenseCategories(categories.data)}
            category={dialog.budget}
            currency={currency}
            onClose={() => setDialog(undefined)}
            onSaved={() => summary.reload()}
           
            summary={shown}
          />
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
            action.report(`Ignored ${ignoredName(dialog)} from now on.`);
          }}
          title={`Always ignore ${ignoredName(dialog)}?`}
          tone="danger"
        >
          This message and every later one {dialog.by === 'merchant' ? 'naming' : 'from'} {ignoredName(dialog)} are skipped. You can delete the rule under Edit rules.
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

function quickAdd({ receivedAt, sender, suggestion }: CapturedMessage) {
  const { amountMinor, currency, direction, transfer } = suggestion;
  if (amountMinor === null || !currency || !direction) return null;
  const base = { title: suggestion.title ?? suggestion.merchant ?? sender, amountMinor, currency, spentOn: suggestion.occurredOn ?? dayKey(new Date(receivedAt)), merchant: suggestion.merchant };
  if (transfer) return { ...base, direction: 'transfer', accountId: transfer.fromAccountId, toAccountId: transfer.toAccountId, remember: true };
  if (direction !== 'received' && !suggestion.category) return null;
  return {
    ...base,
    direction,
    ...(direction === 'received' ? {} : { category: suggestion.category }),
    accountId: suggestion.accountId,
    cardDigits: suggestion.cardDigits,
    ...(suggestion.paymentLabel ? { paymentLabel: suggestion.paymentLabel } : {}),
  };
}

function ReviewCard({
  accountName,
  message,
  onAdd,
  onEdit,
  onIgnore,
  onToggleMessage,
  opened,
}: {
  accountName: (id: string | null) => string | undefined;
  message: CapturedMessage;
  onAdd: (ready: NonNullable<ReturnType<typeof quickAdd>>) => void;
  onEdit: (report: boolean) => void;
  onIgnore: (by?: IgnoreBy) => void;
  onToggleMessage: () => void;
  opened: boolean;
}) {
  const suggested = message.suggestion;
  const name = suggested.title ?? suggested.merchant ?? message.sender;
  const ready = quickAdd(message);
  const fields = [
    ...(suggested.transfer
      ? [
          ['From', accountName(suggested.transfer.fromAccountId) ?? 'Removed account'],
          ['To', accountName(suggested.transfer.toAccountId) ?? 'Removed account'],
        ]
      : [
          ['Account', accountName(suggested.accountId) ?? 'Not matched'],
          ['Category', suggested.direction === 'received' ? 'Income' : suggested.category ? categoryName(suggested.category) : 'Not set'],
        ]),
    ...(suggested.cardDigits ? [['Card', `•••• ${suggested.cardDigits}`]] : []),
    ...(suggested.paymentLabel ? [['Paid with', suggested.paymentLabel]] : []),
    ['Sender', message.sender],
  ];

  return (
    <Card as="li" className="gap-3" padding="sm">
      <div className="flex items-start justify-between gap-3">
        <div className="grid min-w-0 gap-0.5">
          <p className="m-0 truncate text-body text-ink" dir="auto">
            {name}
          </p>
          <p className="m-0 text-small text-muted">
            {[formatDate(suggested.occurredOn ?? dayKey(new Date(message.receivedAt))), suggested.transfer && 'Transfer between your accounts?'].filter(Boolean).join(' · ')}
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
      <dl className="m-0 grid grid-cols-2 gap-x-4 gap-y-2 text-small">
        {fields.map(([label, value]) => (
          <div className="grid min-w-0" key={label}>
            <dt className="text-muted">{label}</dt>
            <dd className="m-0 truncate text-ink" dir="auto">
              {value}
            </dd>
          </div>
        ))}
      </dl>
      {opened && (
        <p className="quoted-text" dir="auto">
          {message.text}
        </p>
      )}
      <div className="flex flex-wrap items-center gap-2">
        {ready ? <AddButton label="Add" onClick={() => onAdd(ready)} primary /> : <IconButton icon="pencil" label="Review and add" onClick={() => onEdit(false)} />}
        <TextButton label={opened ? 'Hide message' : 'Show message'} onClick={onToggleMessage} />
        {
          <span className="ms-auto">
            <ActionsMenu
              items={[
                [
                  { label: 'Edit and add', onSelect: () => onEdit(false) },
                  { label: 'Report parsing', onSelect: () => onEdit(true) },
                ],
                [
                  { label: 'Ignore', onSelect: () => onIgnore() },
                  {
                    label: 'Always ignore',
                    items: [
                      ...(suggested.merchant ? [{ label: suggested.merchant, onSelect: () => onIgnore('merchant') }] : []),
                      ...(suggested.cardDigits ? [{ label: `Card •••• ${suggested.cardDigits}`, onSelect: () => onIgnore('card') }] : []),
                      { label: message.sender, onSelect: () => onIgnore('sender') },
                    ],
                  },
                ],
              ]}
              name={name}
            />
          </span>
        }
      </div>
    </Card>
  );
}

function SpendingSkeleton({ shape, tab }: { shape: number[]; tab: 'overview' | 'budgets' }) {
  if (tab === 'budgets') {
    const [budgeted = 0, budgetRows = 0, stats = 0, otherRows = 0] = shape;
    return (
      <>
        {stats > 0 && (
          <StatGrid>
            {rowsOf(stats).map((stat) => (
              <Stat
                detail={stat < 3 ? <SkeletonLine width="w-40 max-w-full" /> : undefined}
                key={stat}
                label={<SkeletonLine width="w-24" />}
                meter={stat === 0 && <Skeleton className="h-1.5 rounded-full" />}
                value={<SkeletonLine width="w-32" />}
              />
            ))}
          </StatGrid>
        )}
        <Section
          action={
            (
              <span className="flex items-center gap-2">
                <IconButtonSkeleton />
                <AddButtonSkeleton />
              </span>
            )
          }
          title="Budgets"
        >
          {!budgeted ? (
            <Empty loading title={emptyBudgets.title}>
              {emptyBudgets.hint}
            </Empty>
          ) : budgetRows ? (
            <AmountRowsSkeleton metered={budgetRows} rows={budgetRows} />
          ) : (
            <Empty loading title={emptyCategoryBudgets.title}>
              {emptyCategoryBudgets.hint}
            </Empty>
          )}
        </Section>
        {otherRows > 0 && (
          <Section title="Without a budget">
            <AmountRowsSkeleton rows={otherRows} />
          </Section>
        )}
      </>
    );
  }
  const [budgeted = 0, reviewCards = 0, accountRows = 0, chartParts = 0, recentRows = 0, firstRun = 0] = shape;
  if (firstRun) return <SpendingFirstRunSkeleton empty={emptyOverview} />;
  return (
    <>
      <StatGrid>
        {rowsOf(budgeted ? 4 : 2).map((stat) => (
          <Stat
            detail={stat === 0 || stat === (budgeted ? 3 : 1) ? <SkeletonLine width="w-40 max-w-full" /> : undefined}
            key={stat}
            label={<SkeletonLine width="w-24" />}
            meter={budgeted > 0 && stat === 1 && <Skeleton className="h-1.5 rounded-full" />}
            value={<SkeletonLine width="w-32" />}
          />
        ))}
      </StatGrid>
      {reviewCards > 0 && (
        <Section action={<SkeletonLine className="text-small" width="w-4" />} title="To review">
          <ul aria-hidden="true" className="m-0 grid list-none gap-3 p-0 md:grid-cols-2">
            {rowsOf(reviewCards).map((row) => (
              <Card as="li" className="gap-3" key={row} padding="sm">
                <div className="flex items-start justify-between gap-3">
                  <div className="grid gap-0.5">
                    <SkeletonLine width="w-40" />
                    <SkeletonLine className="text-small" width="w-24" />
                  </div>
                  <SkeletonLine className="text-h3" width="w-20" />
                </div>
                <div className="grid grid-cols-2 gap-x-4 gap-y-2 text-small">
                  {rowsOf(4).map((field) => (
                    <div className="grid" key={field}>
                      <SkeletonLine width="w-14" />
                      <SkeletonLine width="w-24" />
                    </div>
                  ))}
                </div>
                <div className="flex gap-2">
                  {<ButtonSkeleton width="w-14" />}
                  <ButtonSkeleton width="w-28" />
                </div>
              </Card>
            ))}
          </ul>
        </Section>
      )}
      <Section action={accountRows > 0 && <ButtonSkeleton width="w-20" />} title="By account">
        {accountRows ? (
          <AmountRowsSkeleton rows={accountRows} />
        ) : (
          <Empty loading title={emptyAccounts.title}>
            {emptyAccounts.hint}
          </Empty>
        )}
      </Section>
      <Section title="By category">
        {chartParts ? (
          <div className="grid gap-4">
            <Skeleton className="h-4 rounded-field" />
            <AmountRowsSkeleton rows={chartParts} />
          </div>
        ) : (
          <Empty loading title={emptyCategories.title}>
            {emptyCategories.hint}
          </Empty>
        )}
      </Section>
      <Section action={recentRows > recentCount && <ButtonSkeleton width="w-20" />} title="Recent">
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

function CategoryChart({ categories, currency, period, rows }: { categories: SpendingCategory[]; currency: string; period: string; rows: SpendingMonth['categories'] }) {
  const spent = rows.filter((row) => row.spentMinor > 0).sort((a, b) => b.spentMinor - a.spentMinor);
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
  const parts = [
    ...charted.map((row) => ({ key: row.category, label: categoryName(row.category), colour: colours.get(row.category) ?? 'gray', spentMinor: row.spentMinor })),
    ...(rest.length ? [{ key: 'rest', label: `${rest.length} more`, colour: 'gray', spentMinor: rest.reduce((sum, row) => sum + row.spentMinor, 0) }] : []),
  ];
  const share = (minor: number) => `${Math.round((minor / total) * 100)}%`;

  return (
    <div className="grid gap-4">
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
      <ul className="panel-rows">
        {parts.map((part) => (
          <ListRow
            href={part.key === 'rest' ? undefined : `${spendingHref('transactions')}?${period}&category=${encodeURIComponent(part.key)}`}
            key={part.key}
            lead={<span aria-hidden="true" className={`swatch-dot tag-${part.colour}`} />}
            meta={share(part.spentMinor)}
            title={part.label}
            trail={<Amount currency={currency} minor={part.spentMinor} />}
          />
        ))}
      </ul>
    </div>
  );
}

const paceText = (pace: Pace, overspent: boolean) =>
  pace.overOn === null ? 'On track' : overspent ? 'Over budget' : `Over by ${formatDay(pace.overOn, { day: 'numeric', month: 'short' })} at this pace`;

function PaceText({ budgetMinor, pace, spentMinor }: { budgetMinor: number; pace: Pace; spentMinor: number }) {
  return <span className={pace.overOn ? 'text-danger' : undefined}>{paceText(pace, spentMinor > budgetMinor)}</span>;
}

function CategoryRows({
  colourOf,
  currency,
  expenses,
  onDelete,
  onEdit,
  onExpense,
  period,
  rows,
}: {
  colourOf: (category: string) => string;
  currency: string;
  expenses: Expense[];
  onDelete?: (category: string) => void;
  onEdit?: (category: string) => void;
  onExpense: (expense: Expense) => void;
  period: string;
  rows: SpendingMonth['categories'];
}) {
  const [open, setOpen] = useState<string>();
  return (
    <ul className="panel-rows">
      {rows.map((row) => {
        const spending = expenses.filter((expense) => expense.category === row.category && (expense.direction === 'spent' || expense.direction === 'refund'));
        const opened = open === row.category;
        const name = categoryName(row.category);
        return (
          <Fragment key={row.category}>
            <ListRow
              meta={(row.budgetMinor === null
                ? [`${spending.length} ${spending.length === 1 ? 'transaction' : 'transactions'}`]
                : [
                    `of ${money(row.budgetMinor, currency)}`,
                    row.pace && paceText(row.pace, row.spentMinor > row.budgetMinor),
                    row.committedMinor > 0 && `${money(row.committedMinor, currency)} still to renew`,
                    row.carriedMinor !== 0 && `${money(row.carriedMinor, currency)} carried over`,
                  ]
              )
                .filter(Boolean)
                .join(' · ')}
              onClick={() => setOpen(opened ? undefined : row.category)}
              selected={opened}
              title={
                <span className="flex items-center gap-2">
                  <span aria-hidden="true" className={`swatch-dot tag-${colourOf(row.category)}`} />
                  {name}
                </span>
              }
              trail={
                <>
                  <Amount currency={currency} danger={row.budgetMinor !== null && row.spentMinor > row.budgetMinor} minor={row.spentMinor} />

                  {onEdit && onDelete && (
                    <ActionsMenu
                      items={[
                        [{ label: 'Edit budget', onSelect: () => onEdit(row.category) }],
                        [{ label: 'Delete', onSelect: () => onDelete(row.category) }],
                      ]}
                      name={name}
                    />
                  )}
                </>
              }
            >
              {row.budgetMinor !== null && <Meter label={`${name} spent of budget`} value={row.budgetMinor ? row.spentMinor / row.budgetMinor : 1} />}
            </ListRow>
            {opened && (
              <li>
                <ul aria-label={`${name} this month`} className="m-0 list-none p-0">
                  {spending.slice(0, drilledCount).map((expense) => (
                    <ListRow
                      className="ps-12"
                      key={expense.id}
                      meta={[formatDate(expense.spentOn), expense.merchant].filter(Boolean).join(' · ')}
                      onClick={() => onExpense(expense)}
                      title={expense.title}
                      trail={<Amount currency={expense.currency} direction={expense.direction} minor={expense.amountMinor} />}
                    />
                  ))}
                  <ListRow
                    className="ps-12"
                    href={`${spendingHref('transactions')}?${period}&category=${encodeURIComponent(row.category)}`}
                    title={`All ${name.toLowerCase()} transactions`}
                    trail={<Icon name="chevron-right" size={16} />}
                  />
                </ul>
              </li>
            )}
          </Fragment>
        );
      })}
    </ul>
  );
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
            return `${category || existing ? 'Saved' : 'Added'} the ${categoryName(chosen).toLowerCase()} budget.`;
          }, 'Could not save the budget')
          .then((done) => done && onClose());
      }}
      submitLabel={category ? 'Save changes' : 'Add budget'}
      title={category ? 'Edit budget' : 'New budget'}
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
          label={category ? `${categoryName(category)} each month` : 'Each month'}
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
      <Toggle checked={rollover} label="Carry what’s left into next month" onChange={setRollover} />
    </FormDialog>
  );
}
