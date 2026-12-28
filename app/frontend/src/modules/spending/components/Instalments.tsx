import { useState } from 'react';
import { ActionsMenu, AddButton, Badge, ConfirmDialog, Empty, ListRow, LoadError, Meter } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { AddButtonSkeleton, AmountRowsSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';
import { Section } from '../../../shared/components/Page';
import { spendingLive, type InstallmentPlan, type MoneyAccount } from '../spending';
import { money } from '../subscriptions';
import { formatDate } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { InstallmentEditor } from './InstallmentEditor';

const empty = { title: 'No instalment plans yet', hint: 'Add a plan to track what is left to pay and get reminded before each payment.' };

export function Instalments({ currency }: { currency: string }) {
  const auth = useAuth();
  const action = useAction();
  const accounts = useResource<MoneyAccount[]>(`/me/accounts`, true, spendingLive);
  const plans = useResource<InstallmentPlan[]>(`/me/installments`, true, spendingLive);
  const [dialog, setDialog] = useState<{ edit: InstallmentPlan | null } | { remove: InstallmentPlan }>();
  const [rows] = useRememberedShape('instalments', plans.data && [plans.data.length], [0]);

  return (
    <Section action={plans.data || plans.error ? <AddButton label="New instalment plan" onClick={() => setDialog({ edit: null })} /> : <AddButtonSkeleton />} title="Instalments">
      {plans.error ? (
        <LoadError compact error={plans.error} onRetry={plans.reload} />
      ) : !plans.data && rows ? (
        <AmountRowsSkeleton metered={rows} rows={rows} />
      ) : !plans.data?.length ? (
        <Empty level={3} loading={!plans.data} title={empty.title}>
          {empty.hint}
        </Empty>
      ) : (
        <ul className="panel-rows">
          {plans.data.map((plan) => (
            <ListRow
              key={plan.id}
              meta={
                plan.status === 'done'
                  ? 'Paid off'
                  : `Next: ${money(plan.monthlyMinor, plan.currency)}, due ${formatDate(plan.nextDueOn!)} · ${money(plan.remainingMinor, plan.currency)} left`
              }
              onClick={() => setDialog({ edit: plan })}
              title={plan.name}
              trail={
                <>
                  <span className="shrink-0 text-small text-muted tabular-nums">
                    {plan.paidCount} of {plan.count}
                  </span>
                  {plan.status === 'missed' && <Badge tone="danger">Missed</Badge>}
                  <ActionsMenu
                    items={[
                      plan.status === 'done'
                        ? []
                        : [
                            {
                              label: 'Mark next payment paid',
                              onSelect: () =>
                                void action.run(async () => {
                                  const updated = await auth.request<InstallmentPlan>(`/installments/${plan.id}/paid`, { method: 'POST' });
                                  plans.mutate((current) => current.map((shown) => (shown.id === plan.id ? updated : shown)));
                                  return `Marked a payment for ${plan.name} as paid.`;
                                }, 'Could not mark the payment'),
                            },
                          ],
                      [{ label: 'Delete', onSelect: () => setDialog({ remove: plan }) }],
                    ]}
                    name={plan.name}
                  />
                </>
              }
            >
              <Meter label={`${plan.name} paid`} value={plan.paidCount / plan.count} />
            </ListRow>
          ))}
        </ul>
      )}

      {dialog && 'edit' in dialog && (
        <InstallmentEditor accounts={accounts.data ?? []} currency={currency} onClose={() => setDialog(undefined)} onSaved={plans.reload} plan={dialog.edit ?? undefined} />
      )}
      {dialog && 'remove' in dialog && (
        <ConfirmDialog
          busyLabel="Deleting…"
          confirmLabel="Delete plan"
          errorFallback="Could not delete the plan"
          onClose={() => setDialog(undefined)}
          onConfirm={async () => {
            await auth.request(`/installments/${dialog.remove.id}`, { method: 'DELETE' });
            plans.mutate((current) => current.filter((shown) => shown.id !== dialog.remove.id));
            action.report(`Deleted ${dialog.remove.name}.`);
          }}
          title={`Delete ${dialog.remove.name}?`}
          tone="danger"
        >
          Reminders stop and the record of paid instalments is deleted.
        </ConfirmDialog>
      )}
    </Section>
  );
}
