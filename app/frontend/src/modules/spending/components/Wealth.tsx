import { useState } from 'react';
import { ActionsMenu, AddButton, ConfirmDialog, DatePicker, Empty, FormDialog, ListRow, LoadError, Meter, Select, TextField } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { Section } from '../../../shared/components/Page';
import { AddButtonSkeleton, AmountRowsSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';
import { assetKindOptions, spendingLive, type Asset, type MoneyAccount, type SavingsGoal } from '../spending';
import { fromMinor, money, toMinor } from '../subscriptions';
import { capitalised, formatDate, formatMoment } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { atMost, moneyAmount, required, useFormErrors } from '../../../shared/lib/validation';
import { CurrencyField } from '../../../shared/components/CurrencyField';
import { Amount } from './Amount';

const emptyGoals = { title: 'No savings goals yet', hint: 'Set an amount to save towards and follow how close you are.' };
const emptyOwned = { title: 'Nothing added yet', hint: 'Add gold, certificates, property or a car to count them in your net worth.' };

export function SavingsGoals({ accounts, currency }: { accounts: MoneyAccount[]; currency: string }) {
  const auth = useAuth();
  const action = useAction();
  const goals = useResource<SavingsGoal[]>(`/me/savings-goals`, true, spendingLive);
  const [dialog, setDialog] = useState<{ edit: SavingsGoal | null } | { add: SavingsGoal } | { remove: SavingsGoal }>();
  const [rows] = useRememberedShape('savings-goals', goals.data && [goals.data.length], [1]);

  return (
    <Section action={goals.data || goals.error ? <AddButton label="New savings goal" onClick={() => setDialog({ edit: null })} /> : <AddButtonSkeleton />} title="Savings goals">
      {goals.error ? (
        <LoadError compact error={goals.error} onRetry={goals.reload} />
      ) : !goals.data && rows ? (
        <AmountRowsSkeleton metered={rows} rows={rows} />
      ) : !goals.data?.length ? (
        <Empty level={3} loading={!goals.data} title={emptyGoals.title}>
          {emptyGoals.hint}
        </Empty>
      ) : (
        <ul className="panel-rows">
          {goals.data.map((goal) => (
            <ListRow
              key={goal.id}
              meta={capitalised(
                [goal.savedMinor === null && 'No exchange rate yet', goal.dueOn && `by ${formatDate(goal.dueOn)}`, accounts.find((account) => account.id === goal.accountId)?.name].filter(Boolean).join(' · '),
              )}
              onClick={() => setDialog({ edit: goal })}
              title={goal.name}
              trail={
                <>
                  {goal.savedMinor !== null && (
                    <span className="shrink-0 text-end max-sm:grid">
                      <Amount currency={goal.currency} minor={goal.savedMinor} />
                      <span className="tabular-nums text-ink max-sm:text-small max-sm:text-muted">{` of ${money(goal.targetMinor, goal.currency)}`}</span>
                    </span>
                  )}
                  <ActionsMenu
                    items={[goal.accountId ? [] : [{ label: 'Add or take out', onSelect: () => setDialog({ add: goal }) }], [{ label: 'Delete', onSelect: () => setDialog({ remove: goal }) }]]}
                    name={goal.name}
                  />
                </>
              }
            >
              <Meter label={`${goal.name} saved`} value={goal.targetMinor ? Math.min(1, Math.max(0, goal.savedMinor ?? 0) / goal.targetMinor) : 1} />
            </ListRow>
          ))}
        </ul>
      )}

      {dialog && 'edit' in dialog && (
        <SavingsGoalEditor accounts={accounts} currency={currency} goal={dialog.edit ?? undefined} onClose={() => setDialog(undefined)} onSaved={goals.reload} />
      )}
      {dialog && 'add' in dialog && <AddToGoal goal={dialog.add} onClose={() => setDialog(undefined)} onSaved={goals.reload} />}
      {dialog && 'remove' in dialog && (
        <ConfirmDialog
          busyLabel="Deleting…"
          confirmLabel="Delete goal"
          errorFallback="Could not delete the goal"
          onClose={() => setDialog(undefined)}
          onConfirm={async () => {
            await auth.request(`/savings-goals/${dialog.remove.id}`, { method: 'DELETE' });
            goals.mutate((current) => current.filter((shown) => shown.id !== dialog.remove.id));
            action.report(`Deleted ${dialog.remove.name}.`);
          }}
          title={`Delete ${dialog.remove.name}?`}
          tone="danger"
        >
          Its progress is lost. Nothing in your accounts changes.
        </ConfirmDialog>
      )}
    </Section>
  );
}

export function OwnedThings({ assets, currency, onChanged }: { assets: Asset[]; currency: string; onChanged: () => void }) {
  const auth = useAuth();
  const action = useAction();
  const [dialog, setDialog] = useState<{ edit: Asset | null } | { remove: Asset }>();

  return (
    <Section action={<AddButton label="Add something you own" onClick={() => setDialog({ edit: null })} />} title="Things you own">
      {assets.length === 0 ? (
        <Empty level={3} title={emptyOwned.title}>
          {emptyOwned.hint}
        </Empty>
      ) : (
        <ul className="panel-rows">
          {assets.map((asset) => (
            <ListRow
              key={asset.id}
              meta={[
                assetKindOptions.find((option) => option.value === asset.kind)?.label,
                asset.ratePercent !== null && `${asset.ratePercent}% a year`,
                asset.maturesOn && `matures ${formatDate(asset.maturesOn)}`,
                `updated ${formatMoment(asset.updatedAt)}`,
              ]
                .filter(Boolean)
                .join(' · ')}
              onClick={() => setDialog({ edit: asset })}
              title={asset.name}
              trail={
                <>
                  <Amount currency={asset.currency} minor={asset.valueMinor} />
                  <ActionsMenu items={[{ label: 'Delete', onSelect: () => setDialog({ remove: asset }) }]} name={asset.name} />
                </>
              }
            />
          ))}
        </ul>
      )}

      {dialog && 'edit' in dialog && <AssetEditor asset={dialog.edit ?? undefined} currency={currency} onClose={() => setDialog(undefined)} onSaved={onChanged} />}
      {dialog && 'remove' in dialog && (
        <ConfirmDialog
          busyLabel="Deleting…"
          confirmLabel="Delete"
          errorFallback={`Could not delete ${dialog.remove.name}`}
          onClose={() => setDialog(undefined)}
          onConfirm={async () => {
            await auth.request(`/assets/${dialog.remove.id}`, { method: 'DELETE' });
            onChanged();
            action.report(`Deleted ${dialog.remove.name}.`);
          }}
          title={`Delete ${dialog.remove.name}?`}
          tone="danger"
        >
          It no longer counts towards your net worth.
        </ConfirmDialog>
      )}
    </Section>
  );
}

function AssetEditor({ asset, currency, onClose, onSaved }: { asset?: Asset; currency: string; onClose: () => void; onSaved: () => void }) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const [kind, setKind] = useState(asset?.kind ?? 'gold');
  const [chosenCurrency, setChosenCurrency] = useState(asset?.currency ?? currency);
  const [maturesOn, setMaturesOn] = useState(asset?.maturesOn ?? '');
  const rate = (value: string) => (!value.trim() || (/^\d+([.,]\d+)?$/.test(value.trim()) && Number(value.replace(',', '.')) <= 100) ? undefined : 'Enter a rate from 0 to 100.');

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel={asset ? 'Saving…' : 'Adding…'}
      onClose={onClose}
      onSubmit={(target) => {
        if (!form.check(target, { name: [required('Give it a name.'), atMost(120, 'Use at most 120 characters.')], value: [required('Enter what it is worth.'), moneyAmount], rate: [rate] })) return;
        const values = new FormData(target);
        const text = (name: string) => String(values.get(name) ?? '').trim();
        const certificate = kind === 'certificate';
        const body = {
          name: text('name'),
          kind,
          currency: chosenCurrency,
          valueMinor: toMinor(text('value'), chosenCurrency),
          ratePercent: certificate && text('rate') ? Number(text('rate').replace(',', '.')) : null,
          maturesOn: certificate && maturesOn ? maturesOn : null,
        };
        void saving
          .run(async () => {
            await auth.request(asset ? `/assets/${asset.id}` : `/me/assets`, { method: asset ? 'PATCH' : 'POST', body: JSON.stringify(body) });
            onSaved();
            return `${asset ? 'Saved' : 'Added'} ${body.name}.`;
          }, 'Could not save it')
          .then((saved) => saved && onClose());
      }}
      submitLabel={asset ? 'Save changes' : 'Add'}
      title={asset ? `Edit ${asset.name}` : 'Add something you own'}
    >
      <TextField autoComplete="off" autoFocus defaultValue={asset?.name} label="Name" maxLength={120} {...form.field('name')} />
      <div className="grid gap-4 sm:grid-cols-2">
        <Select label="Kind" onChange={setKind} options={assetKindOptions} value={kind} />
        <CurrencyField onChange={setChosenCurrency} value={chosenCurrency} />
        <TextField defaultValue={asset ? fromMinor(asset.valueMinor, asset.currency) : ''} inputMode="decimal" label="Worth today" {...form.field('value')} />
        {kind === 'certificate' && <TextField defaultValue={asset?.ratePercent ?? ''} inputMode="decimal" label="Yearly rate % (optional)" {...form.field('rate')} />}
        {kind === 'certificate' && <DatePicker label="Matures on (optional)" onChange={setMaturesOn} value={maturesOn} />}
      </div>
    </FormDialog>
  );
}

function SavingsGoalEditor({
  accounts,
  currency,
  goal,
  onClose,
  onSaved,
}: {
  accounts: MoneyAccount[];
  currency: string;
  goal?: SavingsGoal;
  onClose: () => void;
  onSaved: () => void;
}) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const [chosenCurrency, setChosenCurrency] = useState(goal?.currency ?? currency);
  const [dueOn, setDueOn] = useState(goal?.dueOn ?? '');
  const [accountId, setAccountId] = useState(goal?.accountId ?? '');
  const followable = accounts.filter((account) => !account.archivedAt || account.id === goal?.accountId);

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel={goal ? 'Saving…' : 'Adding…'}
      onClose={onClose}
      onSubmit={(target) => {
        if (!form.check(target, { name: [required('Name the goal.'), atMost(120, 'Use at most 120 characters.')], target: [required('Enter the amount to save.'), moneyAmount] })) return;
        const values = new FormData(target);
        const text = (name: string) => String(values.get(name) ?? '').trim();
        const body = { name: text('name'), currency: chosenCurrency, targetMinor: toMinor(text('target'), chosenCurrency), dueOn: dueOn || null, accountId: accountId || null };
        void saving
          .run(async () => {
            await auth.request(goal ? `/savings-goals/${goal.id}` : `/me/savings-goals`, { method: goal ? 'PATCH' : 'POST', body: JSON.stringify(body) });
            onSaved();
            return `${goal ? 'Saved' : 'Added'} ${body.name}.`;
          }, 'Could not save the goal')
          .then((saved) => saved && onClose());
      }}
      submitLabel={goal ? 'Save changes' : 'Add goal'}
      title={goal ? 'Edit savings goal' : 'New savings goal'}
    >
      <TextField autoComplete="off" autoFocus defaultValue={goal?.name} label="Name" maxLength={120} {...form.field('name')} />
      <div className="grid gap-4 sm:grid-cols-2">
        <TextField defaultValue={goal ? fromMinor(goal.targetMinor, goal.currency) : ''} inputMode="decimal" label="Target" {...form.field('target')} />
        <CurrencyField onChange={setChosenCurrency} value={chosenCurrency} />
        <DatePicker label="By (optional)" onChange={setDueOn} value={dueOn} />
        {followable.length > 0 && (
          <Select label="Follow an account" onChange={setAccountId} options={[{ value: '', label: 'No, I add to it' }, ...followable.map((account) => ({ value: account.id, label: account.name }))]} value={accountId} />
        )}
      </div>
    </FormDialog>
  );
}

function AddToGoal({ goal, onClose, onSaved }: { goal: SavingsGoal; onClose: () => void; onSaved: () => void }) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const [direction, setDirection] = useState<'add' | 'take'>('add');

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel="Saving…"
      onClose={onClose}
      onSubmit={(target) => {
        if (!form.check(target, { amount: [required('Enter an amount.'), moneyAmount] })) return;
        const amountMinor = toMinor(String(new FormData(target).get('amount')).trim(), goal.currency) * (direction === 'take' ? -1 : 1);
        void saving
          .run(async () => {
            await auth.request(`/savings-goals/${goal.id}/add`, { method: 'POST', body: JSON.stringify({ amountMinor }) });
            onSaved();
            return direction === 'take' ? `Took ${money(-amountMinor, goal.currency)} out of ${goal.name}.` : `Added ${money(amountMinor, goal.currency)} to ${goal.name}.`;
          }, 'Could not update the goal')
          .then((saved) => saved && onClose());
      }}
      submitLabel={direction === 'take' ? 'Take out' : 'Add to goal'}
      title="Add or take out"
    >
      <div className="grid gap-4 sm:grid-cols-2">
        <Select
          label="Action"
          onChange={setDirection}
          options={[
            { value: 'add', label: 'Add' },
            { value: 'take', label: 'Take out' },
          ]}
          value={direction}
        />
        <TextField autoFocus inputMode="decimal" label={`Amount (${goal.currency})`} {...form.field('amount')} />
      </div>
    </FormDialog>
  );
}
