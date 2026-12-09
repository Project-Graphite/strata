import { useState } from 'react';
import { Copyable, IconButton, ListRow, LoadError, SectionHeading, Select, TextField } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { UserAvatar } from '../../../shared/components/UserAvatar';

const roles = [{ value: 'view', label: 'Can view' }, { value: 'comment', label: 'Can comment' }, { value: 'edit', label: 'Can edit' }, { value: 'manage', label: 'Can edit and share' }];

interface Person {
  userId: string;
  name: string;
  email: string;
  role: string;
}

export function PagePeople({ href, itemId }: { href: string; itemId: string }) {
  const auth = useAuth();
  const people = useResource<{ people: Person[] }>(`/notes/${itemId}/people`, true, { live: ['page-details'], itemIds: [itemId] });
  const action = useAction();
  const [email, setEmail] = useState('');
  const [role, setRole] = useState('view');
  function save(email: string, role: string) {
    return action.run(async () => {
      await auth.request(`/notes/${itemId}/people`, { method: 'PUT', body: JSON.stringify({ email, role }) });
      people.reload();
      return 'Updated page access.';
    }, 'Could not update page access');
  }
  return <section aria-label="People with page access" className="grid gap-3">
    <SectionHeading action={<Copyable compact value={`${window.location.origin}${href}`} />} level={3} title="People" />
    {people.error ? <LoadError compact error={people.error} onRetry={people.reload} /> : people.data && <>
      <form className="grid grid-cols-[minmax(0,1fr)_auto] items-stretch gap-3 sm:grid-cols-[minmax(0,1fr)_minmax(8rem,auto)_auto]" onSubmit={(event) => { event.preventDefault(); void save(email, role).then((saved) => { if (saved) setEmail(''); }); }}>
        <div className="col-span-2 min-w-0 sm:col-span-1"><TextField label="Account email" maxLength={320} onChange={(event) => setEmail(event.currentTarget.value)} type="email" value={email} /></div>
        <Select label="Access" onChange={setRole} options={roles} value={role} />
        <IconButton disabled={action.busy || !email.trim()} icon="plus" label={action.busy ? 'Adding…' : 'Add this person'} type="submit" />
      </form>
      {people.data.people.length > 0 && <ul className="panel-rows">{people.data.people.map((person) => <ListRow key={person.userId} lead={<UserAvatar name={person.name} userId={person.userId} />} meta={person.email} title={person.name} trail={<>
        <Select aria-label={`Access for ${person.name}`} disabled={action.busy || person.userId === auth.user?.id} onChange={(role) => void save(person.email, role)} options={roles} quiet size="small" value={person.role} />
        {person.userId !== auth.user?.id && <IconButton disabled={action.busy} icon="trash" label={`Remove ${person.name}`} onClick={() => void action.run(async () => {
          await auth.request(`/notes/${itemId}/people/${person.userId}`, { method: 'DELETE' });
          people.reload();
          return 'Removed page access.';
        }, 'Could not remove page access')} />}
      </>} />)}</ul>}
    </>}
  </section>;
}
