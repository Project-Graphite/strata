import { useState } from 'react';
import { Icon, PlainMenu, PlainMenuItem, Tip } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import type { Member } from '../../spaces/spaces';
import type { Task } from '../tasks';
import { useResource } from '../../../shared/api/useResource';
import { UserAvatar } from '../../../shared/components/UserAvatar';

export function AssigneeButton({ onAssign, task }: { onAssign?: (assignee: Task['assignee']) => void; task: Task }) {
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const { user } = useAuth();
  const spaceMembers = useResource<Member[]>(anchor && task.spaceId ? `/spaces/${task.spaceId}/members` : null, true);
  const members = task.spaceId || !user ? spaceMembers : { ...spaceMembers, data: [{ userId: user.id, handle: user.handle, displayName: user.displayName }] };
  const label = task.assignee ? `Assignee: ${task.assignee.displayName}` : 'Unassigned';
  const mark = task.assignee ? (
    <UserAvatar name={task.assignee.displayName} size="sm" userId={task.assignee.id} />
  ) : (
    <span className="assignee-empty">
      <Icon name="user" size={14} />
    </span>
  );
  if (!onAssign)
    return (
      task.assignee && (
        <Tip title={label}>
          <span>{mark}</span>
        </Tip>
      )
    );
  const choose = (assignee: Task['assignee']) => {
    setAnchor(null);
    if (assignee?.id !== task.assignee?.id) onAssign(assignee);
  };
  return (
    <>
      <button aria-haspopup="menu" aria-label={`${label}. Change the assignee of ${task.title}`} className="assignee-button" onClick={(event) => setAnchor(event.currentTarget)} title={label} type="button">
        {mark}
      </button>
      <PlainMenu anchorEl={anchor} onClose={() => setAnchor(null)} open={Boolean(anchor)} slotProps={{ list: { 'aria-label': 'Assignee' }, paper: { className: 'nested-menu min-w-56' } }}>
        <PlainMenuItem onClick={() => choose(null)} selected={!task.assignee}>
          <span className="assignee-empty">
            <Icon name="user" size={14} />
          </span>
          <span className="ms-2">Unassigned</span>
        </PlainMenuItem>
        {members.data ? (
          members.data.map((member) => (
            <PlainMenuItem key={member.userId} onClick={() => choose({ id: member.userId, handle: '', displayName: member.displayName })} selected={task.assignee?.id === member.userId}>
              <UserAvatar name={member.displayName} size="sm" userId={member.userId} />
              <span className="ms-2 min-w-0 truncate">{member.displayName}</span>
            </PlainMenuItem>
          ))
        ) : (
          <PlainMenuItem disabled>{members.error ? 'Could not load the people in this space' : 'Loading people…'}</PlainMenuItem>
        )}
      </PlainMenu>
    </>
  );
}
