import { useState } from 'react';
import { DatePicker, FormDialog, Select, TextField } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { dayKey } from '../../agenda/agenda';
import type { InstallmentPlan, MoneyAccount } from '../spending';
import { fromMinor, toMinor } from '../subscriptions';
import { useAction } from '../../../shared/api/useAction';
import { atMost, moneyAmount, required, useFormErrors } from '../../../shared/lib/validation';
import { CurrencyField } from '../../../shared/components/CurrencyField';

const wholeMonths = (value: string) => (/^\d+$/.test(value.trim()) && Number(value) >= 1 && Number(value) <= 120 ? undefined : 'Enter 1 to 120 months.');

export function InstallmentEditor({
  accounts,
  currency,
  onClose,
  onSaved,
  plan,
}: {
  accounts: MoneyAccount[];
  currency: string;
  onClose: () => void;
  onSaved: () => void;
  plan?: InstallmentPlan;
}) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const [chosenCurrency, setChosenCurrency] = useState(plan?.currency ?? currency);
  const [firstDueOn, setFirstDueOn] = useState(plan?.firstDueOn ?? dayKey(new Date()));
  const [accountId, setAccountId] = useState(plan?.accountId ?? '');
  const payers = accounts.filter((account) => !account.archivedAt || account.id === plan?.accountId);

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel={plan ? 'Saving…' : 'Adding…'}
      onClose={onClose}
      onSubmit={(target) => {
        if (
          !form.check(target, {
            name: [required('Name the plan.'), atMost(120, 'Use at most 120 characters.')],
            monthly: [required('Enter the monthly payment.'), moneyAmount],
            count: [wholeMonths],
          })
        ) {
          return;
        }
        const values = new FormData(target);
        const text = (name: string) => String(values.get(name) ?? '').trim();
        const body = {
          name: text('name'),
          currency: chosenCurrency,
          monthlyMinor: toMinor(text('monthly'), chosenCurrency),
          count: Number(text('count')),
          firstDueOn,
          accountId: accountId || null,
        };
        void saving
          .run(async () => {
            await auth.request(plan ? `/installments/${plan.id}` : `/me/installments`, { method: plan ? 'PATCH' : 'POST', body: JSON.stringify(body) });
            onSaved();
            return `${plan ? 'Saved' : 'Added'} ${body.name}.`;
          }, 'Could not save the plan')
          .then((saved) => saved && onClose());
      }}
      submitLabel={plan ? 'Save changes' : 'Add plan'}
      title={plan ? 'Edit instalment plan' : 'New instalment plan'}
    >
      <TextField autoComplete="off" autoFocus defaultValue={plan?.name} label="Name" maxLength={120} {...form.field('name')} />
      <div className="grid gap-4 sm:grid-cols-2">
        <TextField defaultValue={plan ? fromMinor(plan.monthlyMinor, plan.currency) : ''} inputMode="decimal" label="Monthly payment" {...form.field('monthly')} />
        <CurrencyField onChange={setChosenCurrency} value={chosenCurrency} />
        <TextField defaultValue={plan ? String(plan.count) : '12'} inputMode="numeric" label="Months" {...form.field('count')} />
        <DatePicker label="First payment" onChange={setFirstDueOn} optional={false} value={firstDueOn} />
      </div>
      {payers.length > 0 && (
        <Select label="Paid from" onChange={setAccountId} options={[{ value: '', label: 'None' }, ...payers.map((account) => ({ value: account.id, label: account.name }))]} value={accountId} />
      )}
    </FormDialog>
  );
}
