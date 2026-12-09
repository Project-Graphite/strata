import { useEffect, useMemo, useState } from 'react';
import { Banner, Button, Choice, Dialog, DialogActions, errorMessage, Hint, Select } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { categoryName, expenseCategories, incomeCategories, useCategories, type MerchantRule, type MoneyAccount } from '../spending';
import type { Entry } from '../statement';
import { money, toMinor } from '../subscriptions';
import { formatDate } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { useStatementFile } from './StatementFile';
import { CategoryChips } from './CategoryChips';
import { CurrencyField } from '../../../shared/components/CurrencyField';

const shownAtMost = 200;
const batchSize = 500;

const ruleFor = (rules: MerchantRule[], description: string) =>
  rules.filter((rule) => description.toLowerCase().includes(rule.match.toLowerCase())).sort((a, b) => b.match.length - a.match.length)[0];

const inBatches = <T,>(list: T[]) => Array.from({ length: Math.ceil(list.length / batchSize) }, (_, index) => list.slice(index * batchSize, (index + 1) * batchSize));

export function ExpenseImport({ accounts, currency, onAdded, onClose }: { accounts: MoneyAccount[]; currency: string; onAdded: () => void; onClose: () => void }) {
  const auth = useAuth();
  const adding = useAction();
  const [chosenCurrency, setChosenCurrency] = useState(currency);
  const [accountId, setAccountId] = useState('');
  const statement = useStatementFile(setChosenCurrency);
  const categories = useCategories();
  const rules = useResource<MerchantRule[]>(`/me/merchant-rules`, true);
  const [category, setCategory] = useState('other');
  const [picked, setPicked] = useState<ReadonlyMap<string, string>>(new Map());
  const [ticked, setTicked] = useState<ReadonlyMap<string, boolean>>(new Map());
  const [check, setCheck] = useState<{ key: string; duplicates: ReadonlySet<number>; failed: boolean }>();
  const incomeChoices = incomeCategories(categories.data);
  const incomeDefault = incomeChoices.find((known) => known.name === 'other income')?.name ?? incomeChoices[0]?.name ?? 'other';
  const optionsOf = (income: boolean) => (income ? incomeChoices : expenseCategories(categories.data)).map((known) => ({ value: known.name, label: categoryName(known.name) }));
  const rows = useMemo(
    () =>
      statement.entries.map((entry: Entry, index) => {
        const income = entry.amount > 0;
        const rule = ruleFor(rules.data ?? [], entry.description);
        const key = String(index);
        return {
          key,
          entry,
          income,
          title: rule?.rename ?? entry.description,
          ignored: Boolean(rule?.ignore),
          category: picked.get(key) ?? (income ? incomeDefault : (rule?.category ?? category)),
        };
      }),
    [statement.entries, rules.data, picked, incomeDefault, category],
  );
  const payloadOf = (row: (typeof rows)[number]) => ({
    title: row.title.slice(0, 200),
    amountMinor: toMinor(String(Math.abs(row.entry.amount)), chosenCurrency),
    currency: chosenCurrency,
    spentOn: row.entry.date,
    direction: row.income ? 'received' : 'spent',
    category: row.category,
    merchant: row.entry.description.slice(0, 120),
    accountId: accountId || null,
    ...(row.entry.reference ? { reference: row.entry.reference.slice(0, 80) } : {}),
  });
  const candidates = useMemo(() => rows.map(payloadOf), [rows, chosenCurrency, accountId]);
  const checkKey = useMemo(
    () => JSON.stringify(candidates.map((candidate) => [candidate.spentOn, candidate.amountMinor, candidate.direction, candidate.currency, candidate.accountId, candidate.reference])),
    [candidates],
  );
  const checked = check?.key === checkKey ? check : undefined;
  const checking = candidates.length > 0 && !checked;
  const duplicate = (row: (typeof rows)[number]) => Boolean(checked?.duplicates.has(Number(row.key)));
  const ticks = (row: (typeof rows)[number]) => ticked.get(row.key) ?? !(row.ignored || duplicate(row));
  const chosen = rows.filter(ticks);
  const incoming = chosen.filter((row) => row.income).length;

  useEffect(() => {
    if (candidates.length === 0) return;
    let current = true;
    void Promise.all(
      inBatches(candidates).map((batch) => auth.request<{ duplicates: number[] }>(`/me/expenses/import/check`, { method: 'POST', body: JSON.stringify({ expenses: batch }) })),
    ).then(
      (found) => current && setCheck({ key: checkKey, duplicates: new Set(found.flatMap(({ duplicates: indexes }, batch) => indexes.map((index) => batch * batchSize + index))), failed: false }),
      () => current && setCheck({ key: checkKey, duplicates: new Set(), failed: true }),
    );
    return () => {
      current = false;
    };
  }, [checkKey]);

  return (
    <Dialog onClose={onClose} title="Import a statement">
      <div className="mt-5 grid gap-4">
        <Hint>Choose a CSV export or a PDF statement from your bank, card or wallet. It is read on this device, and only the transactions you keep are saved.</Hint>
        {statement.picker}
        {statement.loaded && (
          <>
            {statement.columns}
            <div className="grid gap-4 sm:grid-cols-2">
              <Select
                label="Account"
                onChange={(value) => {
                  setAccountId(value);
                  const account = accounts.find((known) => known.id === value);
                  if (account) setChosenCurrency(account.currency);
                }}
                options={[{ value: '', label: 'No account' }, ...accounts.filter((account) => !account.archivedAt).map((account) => ({ value: account.id, label: account.name }))]}
                value={accountId}
              />
              <CurrencyField onChange={setChosenCurrency} value={chosenCurrency} />
            </div>
            <CategoryChips categories={expenseCategories(categories.data)} label="Category for spending without a rule" onChange={setCategory} value={category} />
            <Hint>
              {rows.length} transaction{rows.length === 1 ? '' : 's'} read{rows.length > shownAtMost ? `, the first ${shownAtMost} shown` : ''}. Already recorded and ignored ones start unticked.
            </Hint>
            {checked?.failed && <Banner tone="warning">Could not check which of these are already recorded. Look through them before adding.</Banner>}
            {rows.length > 0 && (
              <ul className="panel-rows max-h-96 overflow-y-auto">
                {rows.slice(0, shownAtMost).map((row) => (
                  <Choice
                    checked={ticks(row)}
                    detail={[
                      formatDate(row.entry.date),
                      `${row.income ? '+' : ''}${money(toMinor(String(Math.abs(row.entry.amount)), chosenCurrency), chosenCurrency)}`,
                      row.income && 'Income',
                      duplicate(row) && 'Already recorded',
                      row.ignored && 'Ignored by a rule',
                    ]
                      .filter(Boolean)
                      .join(' · ')}
                    key={row.key}
                    label={row.title}
                    onToggle={() => setTicked((current) => new Map(current).set(row.key, !ticks(row)))}
                    trail={
                      <Select
                        aria-label={`Category of ${row.title}`}
                        onChange={(value) => setPicked((current) => new Map(current).set(row.key, value))}
                        options={optionsOf(row.income)}
                        quiet
                        size="small"
                        value={row.category}
                      />
                    }
                  />
                ))}
              </ul>
            )}
          </>
        )}
        <DialogActions>
          <Button disabled={adding.busy} label="Cancel" large onClick={onClose} />
          <Button
            disabled={chosen.length === 0 || adding.busy || checking}
            label={adding.busy ? 'Adding…' : checking ? 'Checking for duplicates…' : `Add ${chosen.length} transaction${chosen.length === 1 ? '' : 's'}`}
            large
            onClick={() =>
              void adding
                .run(async () => {
                  let added = 0;
                  try {
                    for (const batch of inBatches(chosen)) {
                      added += (await auth.request<{ added: number }>(`/me/expenses/import`, { method: 'POST', body: JSON.stringify({ expenses: batch.map(payloadOf) }) })).added;
                      setTicked((current) => new Map([...current, ...batch.map((row) => [row.key, false] as const)]));
                    }
                  } catch (reason) {
                    if (!added) throw reason;
                    onAdded();
                    throw new Error(`Added ${added} of ${chosen.length} transactions. ${errorMessage(reason, 'Could not add the rest.')}`);
                  }
                  onAdded();
                  return `Added ${added} transaction${added === 1 ? '' : 's'}${incoming ? `, ${incoming} of them income` : ''}.`;
                }, 'Could not add the transactions')
                .then((done) => done && onClose())
            }
            primary
          />
        </DialogActions>
      </div>
    </Dialog>
  );
}
