import { useState } from 'react';
import { ActionsMenu, AddButton, ConfirmDialog, Empty, ListRow, LoadError, Placeholder, Select, Skeleton } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { canInvite, roleOptions, useAllSpaces, type SpaceRole } from '../spaces';
import { formatMoment } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { SpaceInvitations } from '../components/SpaceInvitations';
import { useSpace, useSpaceInvites } from './SpaceLayout';
import { usePagePrimary } from '../../../shared/components/Page';
import { AvatarSkeleton, RowsSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';
import { UserAvatar } from '../../../shared/components/UserAvatar';

interface Member {
  userId: string;
  handle: string;
  displayName: string;
  role: SpaceRole;
  joinedAt: string;
}

const roleLabel = (role: SpaceRole) => roleOptions.find((option) => option.value === role)?.label;

export function SpaceMembers() {
  const auth = useAuth();
  const space = useSpace();
  const { invite, invited } = useSpaceInvites();
  const spaces = useAllSpaces();
  const members = useResource<Member[]>(`/spaces/${space.id}/members`, true);
  const action = useAction();
  const [removing, setRemoving] = useState<Member>();
  const manages = space.role === 'owner';
  const invites = canInvite(space);
  const self = auth.user?.id;
  const [rows] = useRememberedShape(`space-members-${space.id}`, members.data && [members.data.length], [2]);
  usePagePrimary(invites && <AddButton label="Invite people" large onClick={invite} primary />);

  function changeRole(member: Member, role: SpaceRole) {
    void action.run(async () => {
      const updated = await auth.request<Member>(`/spaces/${space.id}/members/${member.userId}`, {
        method: 'PATCH',
        body: JSON.stringify({ role }),
      });
      members.mutate((current) => current.map((shown) => (shown.userId === updated.userId ? updated : shown)));
      if (updated.userId === self) {
        spaces.mutate((current) => current.map((shown) => (shown.id === space.id ? { ...shown, role } : shown)));
      }
      return `${updated.displayName} is now ${role === 'viewer' ? 'a viewer' : `an ${role}`}.`;
    }, 'Could not change that role');
  }

  return (
    <>
      {members.error ? (
        <LoadError error={members.error} onRetry={members.reload} />
      ) : !members.data ? (
        <Placeholder label="Loading the members of this space">
          <RowsSkeleton lead={<AvatarSkeleton />} rows={rows} trail={manages && <Skeleton className="h-10 w-32 shrink-0 rounded-field" />} />
        </Placeholder>
      ) : (
        <ul className="panel-rows">
          {members.data.map((member) => (
            <ListRow
              key={member.userId}
              lead={<UserAvatar name={member.displayName} userId={member.userId} />}
              meta={[`@${member.handle}`, !manages && roleLabel(member.role), `joined ${formatMoment(member.joinedAt)}`].filter(Boolean).join(' · ')}
              title={member.userId === self ? `${member.displayName} · you` : member.displayName}
              trail={
                manages && (
                  <>
                    <Select
                      aria-label={`Role of ${member.displayName}`}
                      className="w-32"
                      disabled={action.busy}
                      onChange={(role) => changeRole(member, role)}
                      options={roleOptions}
                      size="small"
                      value={member.role}
                    />
                    {member.userId !== self ? (
                      <ActionsMenu items={[{ label: 'Remove', onSelect: () => setRemoving(member) }]} name={member.displayName} />
                    ) : (
                      <span aria-hidden="true" className="invisible">
                        <ActionsMenu items={[]} name={member.displayName} />
                      </span>
                    )}
                  </>
                )
              }
            />
          ))}
        </ul>
      )}
      {invites && members.data?.length === 1 && <Empty title="No one else here yet">Invite people by email or @handle. They join when they accept.</Empty>}
      {invites && <SpaceInvitations key={invited} space={space} />}

      {removing && (
        <ConfirmDialog
          busyLabel="Removing…"
          confirmLabel="Remove member"
          errorFallback={`Could not remove ${removing.displayName}`}
          onClose={() => setRemoving(undefined)}
          onConfirm={async () => {
            await auth.request(`/spaces/${space.id}/members/${removing.userId}`, { method: 'DELETE' });
            members.mutate((current) => current.filter((shown) => shown.userId !== removing.userId));
            action.report(`Removed ${removing.displayName}.`);
          }}
          title={`Remove ${removing.displayName}?`}
          tone="danger"
        >
          {removing.displayName} loses access to everything in {space.name} until someone invites them back.
        </ConfirmDialog>
      )}
    </>
  );
}
