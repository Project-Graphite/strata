import { useState } from 'react';
import { ActionsMenu, AddButton, ConfirmDialog, Empty, FormDialog, Hint, Icon, ListRow, LoadError, Placeholder, SectionHeading, Select, Stat, StatGrid, TextButton, TextField, TextLink } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { AccountEditor } from '../components/AccountEditor';
import { AccountBalance, Amount } from '../components/Amount';
import { Section } from '../../../shared/components/Page';
import { AddButtonSkeleton, AmountRowsSkeleton, IconSkeleton, RowsSkeleton, SkeletonLine, StatsSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';
import { SpendingFrame } from '../components/SpendingFrame';
import { MissingRates } from '../components/Stats';
import { OwnedThings, SavingsGoals } from '../components/Wealth';
import {
  accountKindOptions,
  cardKindOptions,
  cardNetworkOptions,
  owedKinds,
  spendingHref,
  spendingLive,
  type AccountCard,
  type CardKind,
  type CardNetwork,
  type MoneyAccount,
  type NetWorth,
  type SeenCard,
  useHomeCurrency,
} from '../spending';
import { money, toMinor } from '../subscriptions';
import { formatDate, formatMoment } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { amountText, atMost, moneyAmount, required, useFormErrors } from '../../../shared/lib/validation';

const emptyAccounts = { title: 'No accounts yet', hint: 'Add your bank accounts, cards, wallets and cash to follow their balances and move money between them.' };
const looseCards = { title: 'Cards without an account', hint: 'Found in your transactions. Save a card to its account and its messages land there by themselves.' };
const kindOf = (account: MoneyAccount) => accountKindOptions.find((option) => option.value === account.kind)!;
const cardName = (card: AccountCard) => {
  const kind = cardKindOptions.find((option) => option.value === card.kind)!.label;
  const network = card.network && cardNetworkOptions.find((option) => option.value === card.network)!.label;
  return `${network ? `${network} ${kind.toLowerCase()}` : kind} •••• ${card.last4}`;
};
const owedSign = (account: MoneyAccount) => (owedKinds.includes(account.kind) ? -1 : 1);
const signed = (minor: number, currency: string) => `${minor > 0 ? '+' : minor < 0 ? '−' : ''}${money(Math.abs(minor), currency)}`;

type Dialog =
  | { account: MoneyAccount | null }
  | { card: AccountCard | null; owner: MoneyAccount | null; last4?: string }
  | { balance: MoneyAccount }
  | { deleteAccount: MoneyAccount }
  | { deleteCard: AccountCard; owner: MoneyAccount }
  | { forgetCard: SeenCard };

export function SpendingAccountsPage() {
  const auth = useAuth();
  const homeCurrency = useHomeCurrency();
  const action = useAction();
  const accounts = useResource<MoneyAccount[]>(`/me/accounts`, true, spendingLive);
  const worth = useResource<NetWorth>(`/me/net-worth`, true, spendingLive);
  const seen = useResource<SeenCard[]>(`/me/cards/seen`, true, spendingLive);
  const [dialog, setDialog] = useState<Dialog>();
  const currency = homeCurrency ?? accounts.data?.[0]?.currency ?? 'EGP';
  const open = accounts.data?.filter((account) => !account.archivedAt) ?? [];
  const archived = accounts.data?.filter((account) => account.archivedAt) ?? [];
  const groups = [
    { title: 'Accounts', accounts: open.filter((account) => !owedKinds.includes(account.kind)) },
    { title: 'What you owe', accounts: open.filter((account) => owedKinds.includes(account.kind)) },
  ].filter((group) => group.accounts.length > 0);
  const [statCount, heldRows, owedRows, cardRows] = useRememberedShape(
    'accounts',
    accounts.data && seen.data && worth.data && [2 + (worth.data.assetsMinor ? 1 : 0) + (worth.data.installmentsMinor ? 1 : 0), ...['Accounts', 'What you owe'].map((title) => groups.find((group) => group.title === title)?.accounts.length ?? 0), seen.data.length] as [number, number, number, number],
    [2, 2, 0, 0],
  );
  const cardAccounts = open.filter((account) => account.kind !== 'cash');
  const reload = () => {
    accounts.reload();
    worth.reload();
  };
  const reloadCards = () => {
    accounts.reload();
    seen.reload();
  };
  const saveSeen = (card: SeenCard) => setDialog({ card: null, owner: cardAccounts.find((account) => account.id === card.accountId) ?? null, last4: card.digits });
  const newAccount = <AddButton label="New account" onClick={() => setDialog({ account: null })} />;
  const archive = (account: MoneyAccount, archived: boolean) =>
    void action.run(async () => {
      await auth.request(`/accounts/${account.id}`, { method: 'PATCH', body: JSON.stringify({ archived }) });
      reload();
      return `${archived ? 'Archived' : 'Restored'} ${account.name}.`;
    }, `Could not ${archived ? 'archive' : 'restore'} the account`);
  const accountRowsOf = (shown: MoneyAccount[]) => (
    <ul className="panel-rows">
      {shown.map((account) => (
        <AccountRows
          account={account}
          funder={accounts.data?.find((other) => other.id === account.fundedByAccountId)?.name}
          key={account.id}
          onArchive={(archived) => archive(account, archived)}
          onDialog={setDialog}
        />
      ))}
    </ul>
  );

  return (
    <SpendingFrame accounts={accounts.data} currency={currency} onChanged={reload} tab="accounts">
      {accounts.error ? (
        <LoadError error={accounts.error} onRetry={accounts.reload} />
      ) : !accounts.data || (!worth.data && !worth.error) || (!seen.data && !seen.error) ? (
        <Placeholder className="grid gap-8" label="Adding up your accounts">
          <StatsSkeleton count={statCount} detail={false} />
          {heldRows + owedRows === 0 ? (
            <Section action={<AddButtonSkeleton />} title="Accounts">
              <Empty loading title={emptyAccounts.title}>
                {emptyAccounts.hint}
              </Empty>
            </Section>
          ) : (
            [heldRows, owedRows].map(
              (rows, index) =>
                rows > 0 && (
                  <section className="grid min-w-0 grid-cols-1 gap-3" key={index}>
                    <SectionHeading action={(index === 0 || heldRows === 0) && <AddButtonSkeleton />} title={<SkeletonLine width="w-32" />} />
                    <RowsSkeleton lead={<IconSkeleton />} rows={rows} trail={<SkeletonLine className="shrink-0" width="w-16" />} />
                  </section>
                ),
            )
          )}
          {cardRows > 0 && (
            <Section description={looseCards.hint} title={looseCards.title}>
              <AmountRowsSkeleton rows={cardRows} />
            </Section>
          )}
        </Placeholder>
      ) : (
        <>
          {worth.error && <LoadError compact error={worth.error} onRetry={worth.reload} />}
          {worth.data && accounts.data.length + worth.data.assets.length > 0 && (
            <StatGrid>
              <Stat label="Net worth" value={<Amount currency={worth.data.currency} minor={worth.data.totalMinor} />} />
              <Stat label="In accounts" value={<Amount currency={worth.data.currency} minor={worth.data.accountsMinor} />} />
              {worth.data.assetsMinor > 0 && <Stat label="Things you own" value={<Amount currency={worth.data.currency} minor={worth.data.assetsMinor} />} />}
              {worth.data.installmentsMinor > 0 && (
                <Stat
                  detail={<TextLink href={spendingHref('recurring')}>See the plans</TextLink>}
                  label="Instalments left"
                  value={<Amount currency={worth.data.currency} minor={worth.data.installmentsMinor} />}
                />
              )}
            </StatGrid>
          )}
          {worth.data && <MissingRates currencies={worth.data.missing} />}

          {groups.length === 0 ? (
            <Section action={newAccount} title="Accounts">
              {archived.length > 0 ? (
                <Hint>All your accounts are archived. Restore one from Archived below, or add a new one.</Hint>
              ) : (
                <Empty level={3} title={emptyAccounts.title}>
                  {emptyAccounts.hint}
                </Empty>
              )}
            </Section>
          ) : (
            groups.map((group, index) => (
              <Section action={index === 0 && newAccount} key={group.title} title={group.title}>
                {accountRowsOf(group.accounts)}
              </Section>
            ))
          )}

          {seen.error && <LoadError compact error={seen.error} onRetry={seen.reload} />}
          {Boolean(seen.data?.length) && (
            <Section description={looseCards.hint} title={looseCards.title}>
              <ul className="panel-rows">
                {seen.data!.map((card) => (
                  <ListRow
                    key={card.digits}
                    meta={`${card.transactions} ${card.transactions === 1 ? 'transaction' : 'transactions'}, last ${formatDate(card.lastSpentOn)}`}
                    onClick={cardAccounts.length > 0 ? () => saveSeen(card) : undefined}
                    title={`•••• ${card.digits}`}
                    trail={
                      <ActionsMenu
                        items={[cardAccounts.length > 0 ? [{ label: 'Save to an account', onSelect: () => saveSeen(card) }] : [], [{ label: 'Forget card', onSelect: () => setDialog({ forgetCard: card }) }]]}
                        name={`Card ending in ${card.digits}`}
                      />
                    }
                  />
                ))}
              </ul>
            </Section>
          )}
        </>
      )}

      <SavingsGoals accounts={accounts.data ?? []} currency={currency} />
      {worth.data && <OwnedThings assets={worth.data.assets} currency={currency} onChanged={worth.reload} />}
      {accounts.data && archived.length > 0 && <Section title="Archived">{accountRowsOf(archived)}</Section>}

      {typeof dialog === 'object' && 'account' in dialog && (
        <AccountEditor account={dialog.account ?? undefined} accounts={accounts.data ?? []} currency={currency} onClose={() => setDialog(undefined)} onSaved={reload} />
      )}
      {typeof dialog === 'object' && 'card' in dialog && (
        <CardDialog
          accounts={cardAccounts}
          card={dialog.card}
          last4={dialog.last4}
          onClose={() => setDialog(undefined)}
          onRemove={dialog.card && dialog.owner ? () => setDialog({ deleteCard: dialog.card!, owner: dialog.owner! }) : undefined}
          onSaved={reloadCards}
          owner={dialog.owner}
        />
      )}
      {typeof dialog === 'object' && 'balance' in dialog && <BalanceDialog account={dialog.balance} onClose={() => setDialog(undefined)} onSaved={reload} />}
      {typeof dialog === 'object' && 'deleteAccount' in dialog && (
        <ConfirmDialog
          busyLabel="Deleting…"
          confirmLabel="Delete account"
          errorFallback="Could not delete the account"
          onClose={() => setDialog(undefined)}
          onConfirm={async () => {
            await auth.request(`/accounts/${dialog.deleteAccount.id}`, { method: 'DELETE' });
            reload();
            action.report(`Deleted ${dialog.deleteAccount.name}.`);
          }}
          title={`Delete ${dialog.deleteAccount.name}?`}
          tone="danger"
        >
          Its transactions stay, but no longer belong to an account. Transfers show “Removed account” instead. Archive it instead to keep its history.
        </ConfirmDialog>
      )}
      {typeof dialog === 'object' && 'deleteCard' in dialog && (
        <ConfirmDialog
          busyLabel="Removing…"
          confirmLabel="Remove card"
          errorFallback="Could not remove the card"
          onClose={() => setDialog(undefined)}
          onConfirm={async () => {
            await auth.request(`/cards/${dialog.deleteCard.id}`, { method: 'DELETE' });
            reloadCards();
            action.report(`Removed the card ending in ${dialog.deleteCard.last4}.`);
          }}
          title={`Remove the card ending in ${dialog.deleteCard.last4}?`}
          tone="danger"
        >
          Its transactions stay on {dialog.owner.name} and keep the card ending.
        </ConfirmDialog>
      )}
      {typeof dialog === 'object' && 'forgetCard' in dialog && (
        <ConfirmDialog
          busyLabel="Forgetting…"
          confirmLabel="Forget card"
          errorFallback="Could not forget the card"
          onClose={() => setDialog(undefined)}
          onConfirm={async () => {
            await auth.request(`/me/cards/seen/${dialog.forgetCard.digits}`, { method: 'DELETE' });
            reloadCards();
            action.report(`Forgot the card ending in ${dialog.forgetCard.digits}.`);
          }}
          title={`Forget the card ending in ${dialog.forgetCard.digits}?`}
          tone="danger"
        >
          The ending is cleared from {dialog.forgetCard.transactions === 1 ? 'its transaction' : `its ${dialog.forgetCard.transactions} transactions`} and leaves the Paid with list. The transactions stay.
        </ConfirmDialog>
      )}
    </SpendingFrame>
  );
}

function AccountRows({
  account,
  funder,
  onArchive,
  onDialog,
}: {
  account: MoneyAccount;
  funder: string | undefined;
  onArchive: (archived: boolean) => void;
  onDialog: (dialog: Dialog) => void;
}) {
  const kind = kindOf(account);
  return (
    <ListRow
      className="[&_.list-row-meta]:whitespace-normal"
      lead={
        <span className={account.colour ? `tag-${account.colour}` : undefined} style={account.colour ? { color: 'var(--tag-color)' } : undefined}>
          <Icon name={account.icon ?? kind.icon} size={18} />
        </span>
      }
      meta={[kind.label, account.cards.map((card) => `•••• ${card.last4}`).join(', '), account.institution, funder && (account.kind === 'credit_card' ? `Paid off from ${funder}` : `Topped up from ${funder}`)].filter(Boolean).join(' · ')}
      href={`${spendingHref('transactions')}?account=${account.id}`}
      title={account.name}
      trail={
        <>
          <AccountBalance account={account} />
          <ActionsMenu
            items={[
              [
                { label: 'Edit', onSelect: () => onDialog({ account }) },
                { label: 'Set balance', onSelect: () => onDialog({ balance: account }) },
                ...(account.kind === 'cash' || account.archivedAt
                  ? []
                  : [
                      {
                        label: 'Cards',
                        items: [
                          account.cards.map((card) => ({ label: cardName(card), onSelect: () => onDialog({ card, owner: account }) })),
                          [{ label: 'Add a card', onSelect: () => onDialog({ card: null, owner: account }) }],
                        ],
                      },
                    ]),
              ],
              [
                account.archivedAt ? { label: 'Restore', onSelect: () => onArchive(false) } : { label: 'Archive', onSelect: () => onArchive(true) },
                { label: 'Delete', onSelect: () => onDialog({ deleteAccount: account }) },
              ],
            ]}
            name={account.name}
          />
        </>
      }
    >
      <BalanceTrend account={account} />
    </ListRow>
  );
}

function BalanceTrend({ account }: { account: MoneyAccount }) {
  const points = [...account.history.map((point) => ({ at: Date.parse(point.at), minor: point.balanceMinor })), { at: Date.now(), minor: account.balanceMinor }].map((point) => ({
    ...point,
    minor: owedSign(account) * point.minor,
  }));
  const [first] = points;
  const low = Math.min(...points.map((point) => point.minor));
  const span = Math.max(...points.map((point) => point.minor)) - low;
  if (!span) return null;
  const duration = points.at(-1)!.at - first!.at || 1;
  return (
    <svg
      aria-label={`Balance ${money(first!.minor, account.currency)} on ${formatMoment(account.history[0]!.at)}, ${money(points.at(-1)!.minor, account.currency)} now`}
      className="h-6 w-40 max-w-full text-muted"
      preserveAspectRatio="none"
      role="img"
      viewBox="0 0 100 24"
    >
      <polyline
        fill="none"
        points={points.map((point) => `${(((point.at - first!.at) / duration) * 100).toFixed(2)},${(22 - ((point.minor - low) / span) * 20).toFixed(2)}`).join(' ')}
        stroke="currentColor"
        strokeLinejoin="round"
        strokeWidth={1.5}
        vectorEffect="non-scaling-stroke"
      />
    </svg>
  );
}

function CardDialog({
  accounts,
  card,
  last4,
  onClose,
  onRemove,
  onSaved,
  owner,
}: {
  accounts: MoneyAccount[];
  card: AccountCard | null;
  last4?: string;
  onClose: () => void;
  onRemove?: () => void;
  onSaved: () => void;
  owner: MoneyAccount | null;
}) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const [accountId, setAccountId] = useState(owner?.id ?? accounts[0]!.id);
  const account = owner && card ? owner : accounts.find((option) => option.id === accountId)!;
  const [network, setNetwork] = useState<CardNetwork | ''>(card?.network ?? '');
  const [chosenKind, setKind] = useState<CardKind | undefined>(card?.kind);
  const kind = chosenKind ?? (account.kind === 'credit_card' ? 'credit' : account.kind === 'prepaid' ? 'prepaid' : 'debit');

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel={card ? 'Saving…' : 'Adding…'}
      onClose={onClose}
      onSubmit={(target) => {
        if (
          !form.check(target, {
            last4: [(value) => (/^\d{4}$/.test(value.trim()) ? undefined : 'Enter the last 4 digits of the card.')],
            label: [atMost(40, 'Use at most 40 characters.')],
          })
        ) {
          return;
        }
        const values = new FormData(target);
        const body = { last4: String(values.get('last4')).trim(), label: String(values.get('label')).trim() || null, network: network || null, kind };
        void saving
          .run(async () => {
            await auth.request(card ? `/cards/${card.id}` : `/accounts/${account.id}/cards`, { method: card ? 'PATCH' : 'POST', body: JSON.stringify(body) });
            onSaved();
            return `${card ? 'Saved' : 'Added'} the card ending in ${body.last4}.`;
          }, 'Could not save the card')
          .then((saved) => saved && onClose());
      }}
      start={onRemove && <TextButton danger disabled={saving.busy} label="Remove card" onClick={onRemove} />}
      submitLabel={card ? 'Save changes' : 'Add card'}
      title={card ? 'Edit card' : 'New card'}
    >
      <div className="grid gap-4 sm:grid-cols-2">
        {!card && (
          <div className="sm:col-span-2">
            <Select label="Account" onChange={setAccountId} options={accounts.map((option) => ({ value: option.id, label: option.name }))} value={accountId} />
          </div>
        )}
        <TextField autoComplete="off" autoFocus defaultValue={card?.last4 ?? last4} inputMode="numeric" label="Card ending" maxLength={4} {...form.field('last4')} />
        <TextField autoComplete="off" defaultValue={card?.label ?? ''} label="Name (optional)" maxLength={40} {...form.field('label')} />
        <Select label="Network" onChange={setNetwork} options={cardNetworkOptions} value={network} />
        <Select label="Kind" onChange={setKind} options={cardKindOptions} value={kind} />
      </div>
    </FormDialog>
  );
}

function BalanceDialog({ account, onClose, onSaved }: { account: MoneyAccount; onClose: () => void; onSaved: () => void }) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const [entered, setEntered] = useState('');
  const enteredMinor = amountText(entered) === null ? null : owedSign(account) * toMinor(entered, account.currency);
  const owed = owedKinds.includes(account.kind);

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel="Saving…"
      onClose={onClose}
      onSubmit={(target) => {
        if (!form.check(target, { balance: [required(`Enter what ${account.name} shows today.`), moneyAmount] }) || enteredMinor === null) return;
        void saving
          .run(async () => {
            const { differenceMinor } = await auth.request<{ differenceMinor: number }>(`/accounts/${account.id}/reconcile`, { method: 'POST', body: JSON.stringify({ balanceMinor: enteredMinor }) });
            onSaved();
            return differenceMinor === 0 ? `${account.name} already matched.` : `Set the balance of ${account.name}, a difference of ${signed(owedSign(account) * differenceMinor, account.currency)}.`;
          }, 'Could not set the balance')
          .then((saved) => saved && onClose());
      }}
      submitLabel="Set balance"
      title={`Set the balance of ${account.name}`}
    >
      <Hint>
        Strata has <AccountBalance account={account} />. Enter what your bank or app shows today; the difference is recorded so the balance matches from now on.
      </Hint>
      <TextField autoFocus inputMode="decimal" label={owed ? 'Owed today' : 'Balance today'} {...form.field('balance')} onChange={(event) => setEntered(event.target.value)} value={entered} />
      {enteredMinor !== null && (
        <p className="m-0 text-small text-muted" role="status">
          {enteredMinor === account.balanceMinor ? 'That matches.' : `Difference: ${signed(owedSign(account) * (enteredMinor - account.balanceMinor), account.currency)}`}
        </p>
      )}
    </FormDialog>
  );
}
