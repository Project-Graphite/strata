import { useState } from 'react';
import { AddButton, Banner, ConfirmDialog, Fieldset, FormDialog, IconButton, Select, tagColors, TextField, type TagColor } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { categoryName, type SpendingCategory } from '../spending';
import { useAction } from '../../../shared/api/useAction';

interface Row extends SpendingCategory {
  key: number;
  previous?: string;
}

const colourOptions = tagColors.map((colour) => ({ value: colour, label: categoryName(colour), leading: <span aria-hidden="true" className={`swatch-dot tag-${colour}`} /> }));

export function CategoriesEditor({ categories, onClose, onSaved }: { categories: SpendingCategory[]; onClose: () => void; onSaved: () => void }) {
  const auth = useAuth();
  const saving = useAction();
  const [rows, setRows] = useState<Row[]>(categories.map((category, key) => ({ ...category, name: categoryName(category.name), key, previous: category.name })));
  const [error, setError] = useState('');
  const [removing, setRemoving] = useState<SpendingCategory[]>();
  const change = (key: number, patch: Partial<Row>) => setRows((current) => current.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  const swap = (row: Row, neighbour: Row) => setRows((current) => current.map((shown) => (shown.key === row.key ? neighbour : shown.key === neighbour.key ? row : shown)));
  const save = () =>
    auth.request(`/me/spending-categories`, {
      method: 'PUT',
      body: JSON.stringify({
        categories: rows.map(({ name, colour, icon, kind, previous }) => ({
          name: previous && name.trim() === categoryName(previous) ? previous : name.trim(),
          colour,
          icon,
          kind,
          ...(previous ? { previous } : {}),
        })),
      }),
    });

  if (removing) {
    return (
      <ConfirmDialog
        busyLabel="Saving…"
        confirmLabel="Save and move"
        errorFallback="Could not save the categories"
        onClose={() => setRemoving(undefined)}
        onConfirm={async () => {
          await save();
          onSaved();
          saving.report('Saved the categories.');
          onClose();
        }}
        title="Move transactions to Other?"
        tone="danger"
      >
        <p className="m-0">Saving moves the transactions in these categories to Other, and removes any budgets for them:</p>
        <ul className="m-0 list-disc pl-5">
          {removing.map((category) => (
            <li key={category.name}>
              {categoryName(category.name)}: {category.uses} transaction{category.uses === 1 ? '' : 's'}
            </li>
          ))}
        </ul>
      </ConfirmDialog>
    );
  }

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel="Saving…"
      onClose={onClose}
      onSubmit={() => {
        const names = rows.map((row) => row.name.trim());
        if (names.some((name) => !name || name.length > 40)) return setError('Name each category in 1 to 40 characters.');
        if (new Set(names.map((name) => name.toLowerCase())).size !== names.length) return setError('Give each category a different name.');
        setError('');
        const inUse = categories.filter((category) => category.uses && !rows.some((row) => row.previous === category.name));
        if (inUse.length) return setRemoving(inUse);
        void saving
          .run(async () => {
            await save();
            onSaved();
            return 'Saved the categories.';
          }, 'Could not save the categories')
          .then((done) => done && onClose());
      }}
      submitLabel="Save changes"
      title="Edit categories"
    >
      {(['expense', 'income'] as const).map((kind) => {
        const legend = kind === 'income' ? 'Income' : 'Spending';
        const shown = rows.filter((row) => row.kind === kind);
        return (
          <Fieldset key={kind} legend={legend}>
            <ul className="m-0 grid list-none gap-2 p-0">
              {shown.map((row, index) => (
                <li className="flex flex-wrap items-center gap-2" key={row.key}>
                  <TextField
                    aria-label={`Name of ${legend.toLowerCase()} category ${index + 1}`}
                    className="min-w-0 flex-1 max-sm:basis-full"
                    disabled={row.previous === 'other'}
                    label=""
                    maxLength={40}
                    onChange={(event) => change(row.key, { name: event.target.value })}
                    value={row.previous === 'other' ? 'Other' : row.name}
                  />
                  <div className="w-36 shrink-0">
                    <Select aria-label={`Colour of ${row.name || 'category'}`} className="w-full" onChange={(colour: TagColor) => change(row.key, { colour })} options={colourOptions} value={row.colour} />
                  </div>
                  <IconButton disabled={index === 0} icon="chevron-up" label={`Move ${row.name} up`} onClick={() => swap(row, shown[index - 1]!)} />
                  <IconButton disabled={index === shown.length - 1} icon="chevron-down" label={`Move ${row.name} down`} onClick={() => swap(row, shown[index + 1]!)} />
                  <IconButton disabled={row.previous === 'other'} icon="x" label={`Remove ${row.name}`} onClick={() => setRows((current) => current.filter((kept) => kept.key !== row.key))} />
                </li>
              ))}
            </ul>
            <AddButton disabled={rows.length >= 40} label={`Add ${kind === 'income' ? 'an income' : 'a spending'} category`} onClick={() => setRows((current) => [...current, { key: Math.max(...current.map((row) => row.key)) + 1, name: '', colour: 'gray', icon: null, kind }])} />
          </Fieldset>
        );
      })}
      {error && <Banner tone="danger">{error}</Banner>}
    </FormDialog>
  );
}
