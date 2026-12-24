import { useState } from 'react';
import { FormDialog, Icon, Select, tagColors, TextButton, TextField, type IconName, type TagColor } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { accountKindOptions, categoryName, owedKinds, type AccountKind, type MoneyAccount } from '../spending';
import { fromMinor, toMinor } from '../subscriptions';
import { useAction } from '../../../shared/api/useAction';
import { atMost, moneyAmount, required, useFormErrors, type Check } from '../../../shared/lib/validation';
import { CurrencyField } from '../../../shared/components/CurrencyField';
import { DayOfMonthField } from './DayOfMonthField';

const listOf = (text: string) =>
  text
    .split(',')
    .map((part) => part.trim())
    .filter(Boolean);

const cardEndings: Check = (value) => (listOf(value).every((part) => /^\d{4}$/.test(part)) ? undefined : 'Enter the last 4 digits of each card, separated by commas.');
const optionalAmount: Check = (value) => (value.trim() ? moneyAmount(value) : undefined);
const colourOptions = [
  { value: '' as const, label: 'No colour' },
  ...tagColors.map((colour) => ({ value: colour, label: categoryName(colour), leading: <span aria-hidden="true" className={`swatch-dot tag-${colour}`} /> })),
];
const accountIcons: IconName[] = ['wallet', 'home', 'lock', 'shield', 'monitor', 'target', 'key', 'clock', 'gift', 'plane', 'user', 'tag'];
const iconOptions = [{ value: '' as const, label: 'By type' }, ...accountIcons.map((icon) => ({ value: icon, label: categoryName(icon), leading: <Icon name={icon} size={16} /> }))];

export function AccountEditor({
  account,
  accounts,
  currency,
  onClose,
  onSaved,
  seen,
}: {
  account?: MoneyAccount;
  accounts: MoneyAccount[];
  currency: string;
  onClose: () => void;
  onSaved: (account: MoneyAccount) => void;
  seen?: { sender: string; cardDigits: string | null };
}) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const [kind, setKind] = useState<AccountKind>(account?.kind ?? 'bank_current');
  const [chosenCurrency, setChosenCurrency] = useState(account?.currency ?? currency);
  const [fundedBy, setFundedBy] = useState(account?.fundedByAccountId ?? '');
  const [colour, setColour] = useState<TagColor | ''>(account?.colour ?? '');
  const [icon, setIcon] = useState<IconName | ''>(account?.icon ?? '');
  const [more, setMore] = useState(Boolean(account?.institution || account?.handle || account?.colour || account?.icon || (account?.fundedByAccountId && account.kind !== 'credit_card')));
  const owed = owedKinds.includes(kind);
  const shownBalance = account ? fromMinor(Math.abs(account.balanceMinor), account.currency) : '';
  const funders = accounts.filter((other) => other.id !== account?.id && (!other.archivedAt || other.id === fundedBy));

  const funderField = funders.length > 0 && (
    <Select
      label={kind === 'credit_card' ? 'Paid off from' : 'Topped up from'}
      onChange={setFundedBy}
      options={[{ value: '', label: 'Not set' }, ...funders.map((other) => ({ value: other.id, label: other.name }))]}
      value={fundedBy}
    />
  );

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel={account ? 'Saving…' : 'Adding…'}
      onClose={onClose}
      onSubmit={(target) => {
        if (
          !form.check(target, {
            name: [required('Name the account.'), atMost(60, 'Use at most 60 characters.')],
            institution: [atMost(60, 'Use at most 60 characters.')],
            handle: [atMost(120, 'Use at most 120 characters.')],
            balance: [optionalAmount],
            creditLimit: [optionalAmount],
            ...(account ? {} : { cardDigits: [cardEndings] }),
          })
        ) {
          return;
        }
        const values = new FormData(target);
        const text = (name: string) => String(values.get(name) ?? '').trim();
        const balance = text('balance');
        const body = {
          name: text('name'),
          kind,
          currency: chosenCurrency,
          institution: text('institution') || null,
          handle: text('handle') || null,
          fundedByAccountId: fundedBy || null,
          colour: colour || null,
          icon: icon || null,
          ...(account ? {} : { cardDigits: listOf(text('cardDigits')) }),
          senders: listOf(text('senders')),
          creditLimitMinor: kind === 'credit_card' && text('creditLimit') ? toMinor(text('creditLimit'), chosenCurrency) : null,
          dueDay: kind === 'credit_card' && text('dueDay') ? Number(text('dueDay')) : null,
          ...(balance === shownBalance && account?.currency === chosenCurrency && owedKinds.includes(account.kind) === owed ? {} : { balanceMinor: (owed ? -1 : 1) * toMinor(balance || '0', chosenCurrency) }),
        };
        void saving
          .run(async () => {
            const saved = await auth.request<MoneyAccount>(account ? `/accounts/${account.id}` : `/me/accounts`, { method: account ? 'PATCH' : 'POST', body: JSON.stringify(body) });
            onSaved(saved);
            return `${account ? 'Saved' : 'Added'} ${body.name}.`;
          }, 'Could not save the account')
          .then((saved) => saved && onClose());
      }}
      submitLabel={account ? 'Save changes' : 'Add account'}
      title={account ? 'Edit account' : 'New account'}
    >
      <TextField autoComplete="off" autoFocus defaultValue={account?.name ?? seen?.sender} label="Name" maxLength={60} {...form.field('name')} />
      <div className="grid gap-4 sm:grid-cols-2">
        <Select label="Type" onChange={setKind} options={accountKindOptions} value={kind} />
        <CurrencyField onChange={setChosenCurrency} value={chosenCurrency} />
        <TextField defaultValue={shownBalance} inputMode="decimal" label={owed ? 'Owed today' : 'Balance today'} {...form.field('balance')} />
        {kind === 'credit_card' && (
          <TextField defaultValue={account?.creditLimitMinor ? fromMinor(account.creditLimitMinor, account.currency) : ''} inputMode="decimal" label="Credit limit (optional)" {...form.field('creditLimit')} />
        )}
        {kind === 'credit_card' && (
          <DayOfMonthField
            defaultValue={account?.dueDay ? String(account.dueDay) : ''}
            emptyLabel="Not set"
            label="Payment due on"
            last={31}
            name="dueDay"
            presets={[{ label: 'Last day', value: '31' }]}
          />
        )}
        {kind === 'credit_card' && funderField}
      </div>
      {kind !== 'cash' && (
        <div className="grid gap-4 sm:grid-cols-2">
          {!account && <TextField defaultValue={seen?.cardDigits ?? ''} inputMode="numeric" label="Card endings (optional)" placeholder="1234, 5678" {...form.field('cardDigits')} />}
          <TextField defaultValue={account?.senders.join(', ') ?? seen?.sender} label="Names its messages come from (optional)" placeholder="CIB, InstaPay" {...form.field('senders')} />
        </div>
      )}
      {more ? (
        <div className="grid gap-4 sm:grid-cols-2">
          <TextField autoComplete="off" defaultValue={account?.institution ?? ''} label="Bank or provider (optional)" maxLength={60} {...form.field('institution')} />
          {kind !== 'cash' && (
            <TextField autoComplete="off" defaultValue={account?.handle ?? ''} dir="auto" label="InstaPay address or wallet number (optional)" maxLength={120} {...form.field('handle')} />
          )}
          {kind !== 'credit_card' && funderField}
          <Select label="Colour" onChange={setColour} options={colourOptions} value={colour} />
          <Select label="Icon" onChange={setIcon} options={iconOptions} value={icon} />
        </div>
      ) : (
        <TextButton label="More details" onClick={() => setMore(true)} />
      )}
    </FormDialog>
  );
}
