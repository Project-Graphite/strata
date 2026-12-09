import { useSearchParams } from 'react-router';
import { Empty, FilterMenu, formatDay, ListRow, LoadError, Placeholder, Skeleton, Stat, StatGrid, TextLink } from '../../../ui';
import { Amount } from '../components/Amount';
import { Section } from '../../../shared/components/Page';
import { rowsOf, RowsSkeleton, SkeletonLine, useRememberedShape } from '../../../shared/components/Skeletons';
import { SpendingFirstRunSkeleton, SpendingFrame } from '../components/SpendingFrame';
import { categoryName, spendingHref, spendingLive, type SpendingInsights } from '../spending';
import { fromMinor, money } from '../subscriptions';
import { useWeekStart } from '../../tasks/tasks';
import { formatDate, formatMonth, formatRange } from '../../../shared/lib/time';
import { useResource } from '../../../shared/api/useResource';
import { MissingRates } from '../components/Stats';

const shade = (share: number) => `color-mix(in oklab, var(--color-ink) ${Math.round(12 + share * 32)}%, var(--color-surface))`;
const weekdays = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const leadOf = (days: SpendingInsights['days'], weekStart: number) => (new Date(`${days[0]!.day}T00:00:00Z`).getUTCDay() - weekStart + 7) % 7;
const spans = ['3', '6', '12', '24'] as const;
const emptyInsights = { title: 'Nothing to look back on yet', hint: 'Add or import transactions, or connect your phone, to see how your spending moves from month to month.' };
const emptyCompared = { title: 'Nothing spent in either month', hint: 'Categories show here once there is spending to compare.' };
const emptyMerchants = { title: 'No spending in these months', hint: 'The places you spend the most show here.' };
const labelOf = (period: SpendingInsights['periods'][number]) => formatMonth(period.until);

export function SpendingInsightsPage() {
  const [params, setParams] = useSearchParams();
  const span = spans.find((value) => value === params.get('months')) ?? '6';
  const insights = useResource<SpendingInsights>(`/me/spending/insights?months=${span}`, true, spendingLive);
  const shown = insights.data;
  const weekStart = useWeekStart() ?? 0;
  const [periodRows, categoryRows, merchantRows, leadCells, dayCells, empty] = useRememberedShape(
    `spending-insights-${span}`,
    shown && [
      shown.periods.length,
      new Set(shown.periods.slice(-2).flatMap((period) => period.categories.map((row) => row.category))).size,
      shown.merchants.length,
      leadOf(shown.days, weekStart),
      shown.days.length,
      quiet(shown) ? 1 : 0,
    ],
    [Number(span), 4, 5, 3, 31, 0],
  );

  return (
    <SpendingFrame
      currency={shown?.currency}
      empty={shown && quiet(shown) ? emptyInsights : undefined}
      onChanged={insights.reload}
      tab="insights"
      toolbar={
        <FilterMenu
          groups={[
            {
              label: 'Look back over',
              options: spans.map((value) => ({
                active: value === span,
                label: `${value} months`,
                onSelect: () =>
                  setParams((current) => {
                    const next = new URLSearchParams(current);
                    next.set('months', value);
                    return next;
                  }),
              })),
            },
          ]}
          label="Filter insights"
        />
      }
    >
      {insights.error ? (
        <LoadError error={insights.error} onRetry={insights.reload} />
      ) : !shown ? (
        <Placeholder className="grid gap-8" label="Looking back over your spending">
          {empty ? (
            <SpendingFirstRunSkeleton empty={emptyInsights} />
          ) : (
            <>
              <StatGrid>
                {rowsOf(3).map((stat) => (
                  <Stat detail={stat === 2 ? <SkeletonLine width="w-24" /> : undefined} key={stat} label={<SkeletonLine width="w-24" />} value={<SkeletonLine width="w-32" />} />
                ))}
              </StatGrid>
              <div className="grid items-start gap-8 lg:grid-cols-2">
                <Section title="Spent each month">
                  <MonthBarsSkeleton rows={periodRows} />
                  <TableSkeleton columns={3} rows={periodRows} />
                </Section>
                <Section title="Compared with the month before">
                  {categoryRows ? (
                    <TableSkeleton columns={4} rows={categoryRows} />
                  ) : (
                    <Empty loading title={emptyCompared.title}>
                      {emptyCompared.hint}
                    </Empty>
                  )}
                </Section>
                <Section title="Where it went">
                  {merchantRows ? (
                    <RowsSkeleton rows={merchantRows} trail={<SkeletonLine className="shrink-0" width="w-16" />} />
                  ) : (
                    <Empty loading title={emptyMerchants.title}>
                      {emptyMerchants.hint}
                    </Empty>
                  )}
                </Section>
                <Section title="Day by day">
                  <div className="grid grid-cols-7 gap-0.5 text-small">
                    {weekdays.map((weekday) => (
                      <SkeletonLine className="justify-center" key={weekday} width="w-6" />
                    ))}
                  </div>
                  <div className="grid grid-cols-7 gap-0.5">
                    {rowsOf(leadCells).map((cell) => (
                      <span key={`lead-${cell}`} />
                    ))}
                    {rowsOf(dayCells).map((cell) => (
                      <Skeleton className="aspect-square h-auto rounded-field" key={cell} />
                    ))}
                  </div>
                </Section>
              </div>
            </>
          )}
        </Placeholder>
      ) : (
        !quiet(shown) && <Insights insights={shown} weekStart={weekStart} />
      )}
    </SpendingFrame>
  );
}

const quiet = (insights: SpendingInsights) => insights.periods.every((period) => period.spentMinor === 0 && period.receivedMinor === 0);

function MonthBarsSkeleton({ rows }: { rows: number }) {
  return (
    <ul aria-hidden="true" className="m-0 grid list-none gap-2 p-0">
      {rowsOf(rows).map((row) => (
        <li className="grid grid-cols-[7rem_minmax(0,1fr)_auto] items-center gap-3 text-small" key={row}>
          <SkeletonLine width="w-20" />
          <Skeleton className="h-2 rounded-full" />
          <SkeletonLine width="w-20" />
        </li>
      ))}
    </ul>
  );
}

function TableSkeleton({ columns, rows }: { columns: number; rows: number }) {
  const cells = (Cell: 'th' | 'td') =>
    rowsOf(columns).map((column) => (
      <Cell key={column}>
        <SkeletonLine className={column ? 'justify-end' : ''} width={column ? 'w-14' : 'w-24'} />
      </Cell>
    ));
  return (
    <div className="overflow-x-auto">
      <table className="insights-table">
        <thead>
          <tr>{cells('th')}</tr>
        </thead>
        <tbody>
          {rowsOf(rows).map((row) => (
            <tr key={row}>{cells('td')}</tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function Insights({ insights, weekStart }: { insights: SpendingInsights; weekStart: number }) {
  const { currency, periods, merchants, days } = insights;
  const highest = Math.max(1, ...periods.map((period) => period.spentMinor));
  const busiestMonth = periods.reduce((best, period) => (period.spentMinor > best.spentMinor ? period : best), periods[0]!);
  const totalMinor = periods.reduce((total, period) => total + period.spentMinor, 0);
  const [previous, current] = periods.slice(-2) as [SpendingInsights['periods'][number], SpendingInsights['periods'][number]];
  const categories = [...new Set([...current.categories, ...previous.categories].map((row) => row.category))].map((category) => {
    const now = current.categories.find((row) => row.category === category)?.spentMinor ?? 0;
    const before = previous.categories.find((row) => row.category === category)?.spentMinor ?? 0;
    return { category, now, before, change: now - before };
  });
  const busiest = Math.max(1, ...days.map((day) => day.spentMinor));
  const lead = leadOf(days, weekStart);
  const averaged = periods.slice(0, -1).filter((period) => period.spentMinor !== 0);

  return (
    <>
      <StatGrid>
        <Stat label={`Spent over ${periods.length} months`} value={<Amount currency={currency} minor={totalMinor} />} />
        <Stat
          label={averaged.length ? `Average of ${averaged.length} full month${averaged.length === 1 ? '' : 's'}` : 'This month so far'}
          value={<Amount currency={currency} minor={averaged.length ? Math.round(averaged.reduce((total, period) => total + period.spentMinor, 0) / averaged.length) : current.spentMinor} />}
        />
        <Stat detail={labelOf(busiestMonth)} label="Highest month" value={<Amount currency={currency} minor={busiestMonth.spentMinor} />} />
      </StatGrid>
      <MissingRates currencies={insights.missing} />
      <div className="grid items-start gap-8 lg:grid-cols-2">
        <Section title="Spent each month">
          <ul aria-hidden="true" className="m-0 grid list-none gap-2 p-0">
            {periods.map((period) => (
              <li className="grid grid-cols-[7rem_minmax(0,1fr)_auto] items-center gap-3 text-small" key={period.month}>
                <span className="text-muted">{labelOf(period)}</span>
                <span className="h-2 overflow-hidden rounded-full bg-line-soft">
                  <span className="block h-full rounded-full bg-ink" style={{ width: `${(period.spentMinor / highest) * 100}%` }} />
                </span>
                <span className="text-right tabular-nums text-ink">{money(period.spentMinor, currency)}</span>
              </li>
            ))}
          </ul>
          <div className="overflow-x-auto">
            <table className="insights-table">
              <thead>
                <tr>
                  <th scope="col">Month</th>
                  <th scope="col">Spent</th>
                  <th scope="col">Received</th>
                </tr>
              </thead>
              <tbody>
                {periods.map((period) => (
                  <tr key={period.month}>
                    <th scope="row">{formatRange(period.from, period.until)}</th>
                    <td>{money(period.spentMinor, currency)}</td>
                    <td>{money(period.receivedMinor, currency)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Section>

        <Section title="Compared with the month before">
          {categories.length === 0 ? (
            <Empty level={3} title={emptyCompared.title}>
              {emptyCompared.hint}
            </Empty>
          ) : (
            <div className="overflow-x-auto">
              <table className="insights-table">
                <thead>
                  <tr>
                    <th scope="col">Category</th>
                    <th scope="col">This month</th>
                    <th scope="col">Month before</th>
                    <th scope="col">Change</th>
                  </tr>
                </thead>
                <tbody>
                  {categories
                    .sort((a, b) => Math.abs(b.change) - Math.abs(a.change))
                    .map((row) => (
                      <tr key={row.category}>
                        <th scope="row">
                          <TextLink href={`${spendingHref('transactions')}?from=${previous.from}&until=${current.until}&category=${encodeURIComponent(row.category)}`}>{categoryName(row.category)}</TextLink>
                        </th>
                        <td>{money(row.now, currency)}</td>
                        <td>{money(row.before, currency)}</td>
                        <td>{`${row.change > 0 ? '+' : row.change < 0 ? '−' : ''}${money(Math.abs(row.change), currency)}`}</td>
                      </tr>
                    ))}
                </tbody>
              </table>
            </div>
          )}
        </Section>

        <Section title="Where it went">
          {merchants.length === 0 ? (
            <Empty level={3} title={emptyMerchants.title}>
              {emptyMerchants.hint}
            </Empty>
          ) : (
            <ul className="panel-rows">
              {merchants.map((merchant) => (
                <ListRow
                  key={merchant.merchantId ?? merchant.merchant}
                  meta={<>{merchant.count} {merchant.count === 1 ? 'time' : 'times'} · {money(merchant.averageMinor, currency)} on average · last {formatDate(merchant.lastOn)}</>}
                  title={merchant.merchant}
                  trail={<Amount currency={currency} minor={merchant.totalMinor} />}
                />
              ))}
            </ul>
          )}
        </Section>

        <Section title={`Day by day in ${labelOf(current)}`}>
          <div aria-hidden="true" className="grid grid-cols-7 gap-0.5 text-center text-small text-muted">
            {[...weekdays.slice(weekStart), ...weekdays.slice(0, weekStart)].map((weekday) => (
              <span key={weekday}>{weekday}</span>
            ))}
          </div>
          <div className="grid grid-cols-7 gap-0.5" role="list">
            {Array.from({ length: lead }, (_, index) => (
              <span aria-hidden="true" key={`lead-${index}`} />
            ))}
            {days.map((day) => (
              <span
                aria-label={`${formatDay(day.day, { weekday: 'short', day: 'numeric', month: 'short' })}: ${money(day.spentMinor, currency)}`}
                className="spend-day content-center"
                key={day.day}
                role="listitem"
                style={day.spentMinor > 0 ? { background: shade(day.spentMinor / busiest), color: 'var(--color-ink)' } : undefined}
                title={`${formatDay(day.day, { weekday: 'short', day: 'numeric', month: 'short' })}: ${money(day.spentMinor, currency)}`}
              >
                {Number(day.day.slice(8))}
                {day.spentMinor > 0 && <span className="text-[0.625rem] tabular-nums">{new Intl.NumberFormat(undefined, { notation: 'compact', maximumFractionDigits: 1 }).format(Number(fromMinor(day.spentMinor, currency)))}</span>}
              </span>
            ))}
          </div>
        </Section>
      </div>
    </>
  );
}
