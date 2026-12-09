import { useEffect } from 'react';
import { useNavigate } from 'react-router';
import { AddButton, Empty, ListRow, LoadError, Placeholder } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { useMovePageToTrash } from '../../notes/components/MovePageToTrash';
import { NoteMark, NoteTitle } from '../../notes/components/NoteMark';
import { PageActionsMenu } from '../../notes/components/PageActionsMenu';
import { Section, usePagePrimary } from '../../../shared/components/Page';
import { IconSkeleton, RowsSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';
import { builtInTemplates, flattenTree, noteHref, noteTitle, type Note } from '../../notes/notes';
import { capitalised, formatMoment } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { useSpace, useSpaceMenu } from './SpaceLayout';

const empty = { title: 'No pages yet', hint: 'Pages and boards you add to this space show up here.' };

const nested = ['', 'ps-12', 'ps-20', 'ps-28'];

function PageRow({ depth = 0, note, onTrash }: { depth?: number; note: Note; onTrash?: () => void }) {
  return (
    <ListRow
      className={nested[Math.min(depth, nested.length - 1)]}
      href={noteHref(note)}
      lead={<NoteMark note={note} />}
      meta={capitalised([note.kind === 'board' && 'Board', note.pinnedAt && 'Pinned', formatMoment(note.updatedAt)].filter(Boolean).join(' · '))}
      title={<NoteTitle note={note} />}
      trail={<PageActionsMenu note={note} onTrash={onTrash} />}
    />
  );
}

export function SpaceNotes() {
  const auth = useAuth();
  const space = useSpace();
  const navigate = useNavigate();
  const notes = useResource<Note[]>(`/spaces/${space.id}/notes`, true, { live: ['page-details', 'pages', 'items'], spaceId: space.id });
  const creating = useAction();
  const editable = space.role !== 'viewer';
  const moveToTrash = useMovePageToTrash(notes.reload, notes.reload);
  const trash = (note: Note) => (editable ? () => moveToTrash(note, (notes.data ?? []).filter((child) => child.parentId === note.id).length) : undefined);
  const pages = notes.data?.filter((note) => !note.template && note.kind !== 'board') ?? [];
  const templates = notes.data?.filter((note) => note.template) ?? [];
  const branches = flattenTree(pages);
  const [pageRows, templateRows] = useRememberedShape(`space-pages-${space.id}`, notes.data && [branches.length, templates.length], [4, 0]);
  const setMenu = useSpaceMenu();
  usePagePrimary(editable && <AddButton disabled={creating.busy} label="New page" large onClick={() => create({})} primary />);

  function create(body: Record<string, string | boolean>) {
    void creating.run(async () => {
      const created = await auth.request<Note>(`/spaces/${space.id}/notes`, { method: 'POST', body: JSON.stringify(body) });
      navigate(noteHref(created));
      return '';
    }, 'Could not add the page');
  }

  useEffect(() => {
    if (!editable) return;
    setMenu([
      [
        {
          label: 'New',
          items: [
            { label: 'Page', onSelect: () => create({}) },
            { label: 'Board', onSelect: () => create({ board: true }) },
            {
              label: 'From a template',
              items: [
                ...builtInTemplates.map(([template, label]) => ({ label, onSelect: () => create({ template, title: label }) })),
                ...(notes.data ?? []).filter((note) => note.template).map((note) => ({ label: noteTitle(note), onSelect: () => create({ fromNoteId: note.id, title: note.title }) })),
              ],
            },
          ],
        },
      ],
    ]);
    return () => setMenu([]);
  }, [editable, notes.data, setMenu]);

  return (
    <>
      {notes.error ? (
        <LoadError error={notes.error} onRetry={notes.reload} />
      ) : !notes.data ? (
        <Placeholder className="grid gap-8" label="Loading the pages in this space">
          {pageRows ? (
            <RowsSkeleton lead={<IconSkeleton />} rows={pageRows} />
          ) : (
            <Empty loading title={empty.title}>
              {empty.hint}
            </Empty>
          )}
          {templateRows > 0 && (
            <Section title="Templates">
              <RowsSkeleton lead={<IconSkeleton />} rows={templateRows} />
            </Section>
          )}
        </Placeholder>
      ) : branches.length === 0 ? (
        <Empty title={empty.title}>{empty.hint}</Empty>
      ) : (
        <ul className="panel-rows">
          {branches.map(({ note, depth }) => (
            <PageRow depth={depth} key={note.id} note={note} onTrash={trash(note)} />
          ))}
        </ul>
      )}
      {templates.length > 0 && (
        <Section title="Templates">
          <ul className="panel-rows">
            {templates.map((note) => (
              <PageRow key={note.id} note={note} onTrash={trash(note)} />
            ))}
          </ul>
        </Section>
      )}
    </>
  );
}
