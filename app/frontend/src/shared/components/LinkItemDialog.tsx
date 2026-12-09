import { useState, type ReactNode } from 'react';
import { FormDialog, Hint, Select, type SelectOption } from '../../ui';

export function LinkItemDialog({
  busy = false,
  choices,
  empty,
  failure,
  noun,
  onClose,
  onLink,
  title,
}: {
  busy?: boolean;
  choices?: SelectOption[];
  empty: string;
  failure?: ReactNode;
  noun: 'task' | 'event';
  onClose: () => void;
  onLink: (id: string) => void;
  title: string;
}) {
  const [chosen, setChosen] = useState('');
  return (
    <FormDialog busy={busy} busyLabel="Linking…" onClose={onClose} onSubmit={() => onLink(chosen)} submitDisabled={!chosen} submitLabel={`Link ${noun}`} title={title}>
      {failure || (choices && choices.length === 0 ? (
        <Hint>{empty}</Hint>
      ) : (
        <Select
          label={noun === 'task' ? 'Task' : 'Event'}
          onChange={setChosen}
          options={choices ?? []}
          placeholder={choices ? `Choose ${noun === 'task' ? 'a task' : 'an event'}` : `Loading ${noun}s…`}
          searchable
          value={chosen}
        />
      ))}
    </FormDialog>
  );
}
