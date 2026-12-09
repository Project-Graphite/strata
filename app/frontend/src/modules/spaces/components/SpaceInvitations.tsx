import { useState } from 'react';
import { ActionsMenu, ConfirmDialog, FormDialog, ListRow, LoadError, Placeholder, Select, TextAreaField, TextField } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { noteChecks, type SentInvitation } from '../invitations';
import { roleOptions, type Space } from '../spaces';
import { formatMoment } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { required, useFormErrors } from '../../../shared/lib/validation';
import { Section } from '../../../shared/components/Page';
import { IconButtonSkeleton, RowsSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';

const invitee = (invitation: SentInvitation) => (invitation.invitee ? `${invitation.invitee.displayName} (@${invitation.invitee.handle})` : (invitation.email ?? 'Invite link'));

export function SpaceInvitations({ space }: { space: Space }) {
  const auth = useAuth();
  const pending = useResource<SentInvitation[]>(`/spaces/${space.id}/invitations`, true);
  const { report } = useAction();
  const [withdrawing, setWithdrawing] = useState<SentInvitation>();
  const [rows] = useRememberedShape(`space-invitations-${space.id}`, pending.data && [pending.data.length], [0]);
  if (pending.data?.length === 0 || (!pending.data && !pending.error && !rows)) return null;

  return (
    <Section title="Waiting for an answer">
      {pending.error ? (
        <LoadError compact error={pending.error} onRetry={pending.reload} />
      ) : !pending.data ? (
        <Placeholder label="Loading the invites waiting for an answer">
          <RowsSkeleton rows={rows} trail={<IconButtonSkeleton />} />
        </Placeholder>
      ) : (
        <ul className="panel-rows">
          {pending.data.map((invitation) => (
            <ListRow
              key={invitation.id}
              meta={`As ${invitation.role === 'viewer' ? 'a' : 'an'} ${roleOptions.find((option) => option.value === invitation.role)?.label.toLowerCase()} · sent ${formatMoment(invitation.createdAt)}`}
              title={invitee(invitation)}
              trail={<ActionsMenu items={[{ label: 'Withdraw', onSelect: () => setWithdrawing(invitation) }]} name={invitee(invitation)} />}
            />
          ))}
        </ul>
      )}

      {withdrawing && (
        <ConfirmDialog
          busyLabel="Withdrawing…"
          confirmLabel="Withdraw invite"
          errorFallback="Could not withdraw the invite"
          onClose={() => setWithdrawing(undefined)}
          onConfirm={async () => {
            await auth.request(`/invitations/${withdrawing.id}`, { method: 'DELETE' });
            pending.mutate((current) => current.filter((shown) => shown.id !== withdrawing.id));
            report(`Withdrew the invite to ${invitee(withdrawing)}.`);
          }}
          title={`Withdraw the invite to ${invitee(withdrawing)}?`}
          tone="danger"
        >
          The invite stops working straight away.
        </ConfirmDialog>
      )}
    </Section>
  );
}

export function InviteToSpaceDialog({ onClose, onInvited, space }: { onClose: () => void; onInvited: () => void; space: Space }) {
  const auth = useAuth();
  const inviting = useAction();
  const form = useFormErrors();

  return (
    <FormDialog
      busy={inviting.busy}
      busyLabel="Sending…"
      onClose={onClose}
      onSubmit={(target) => {
        if (!form.check(target, { who: [required('Enter an email address or a @handle.')], note: noteChecks })) return;
        const values = new FormData(target);
        const who = String(values.get('who')).trim();
        const note = String(values.get('note')).trim();
        void inviting.run(async () => {
          const created = await auth.request<{ invitation: SentInvitation; emailed: boolean }>(`/spaces/${space.id}/invitations`, {
            method: 'POST',
            body: JSON.stringify({
              ...(who.includes('@') && !who.startsWith('@') ? { email: who } : { handle: who }),
              role: values.get('role'),
              ...(note ? { note } : {}),
            }),
          });
          onInvited();
          return created.emailed ? `Invited ${who}.` : `Invited ${who}, but the email couldn’t be sent.`;
        }, 'Could not send the invite');
      }}
      submitLabel="Send invite"
      title="Invite people"
    >
      <TextField
        autoCapitalize="none"
        autoComplete="off"
        autoFocus
        label="Email or @handle"
        spellCheck={false}
        {...form.field('who')}
      />
      <Select defaultValue={space.defaults?.access.inviteRole ?? 'editor'} label="Role" name="role" options={space.role === 'owner' ? roleOptions : roleOptions.filter((role) => role.value !== 'owner')} />
      <TextAreaField label="Note (optional)" maxLength={280} rows={2} {...form.field('note')} />
    </FormDialog>
  );
}
