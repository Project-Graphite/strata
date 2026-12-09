import { createContext, useContext, useEffect, useRef, useState, type KeyboardEvent, type ReactNode } from 'react';
import { useNavigate } from 'react-router';
import { ActionsMenu, AddButton, Button, Empty, Icon, ListRow, LoadError, Placeholder, RowText, SearchField, TextButton, useLink, type IconName } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { PageActionsMenu } from '../components/PageActionsMenu';
import { Drafts } from '../components/Drafts';
import { ImportPages } from '../import/ImportPages';
import { useCanTrash, useMovePageToTrash } from '../components/MovePageToTrash';
import { NoteMark, NoteTitle } from '../components/NoteMark';
import { Page } from '../../../shared/components/Page';
import { useSectionTabs } from '../../../shared/navigation/navigation';
import { IconSkeleton, RowsSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';
import { announcePagesChanged, childPagesPath, nestedUnder, noteEdited, noteHref, notesPath, noteTitle, onPagesChanged, pageIndent, type ChildPages, type Note, type PagesSection } from '../notes';
import { homePath, useCurrentSpace } from '../../spaces/spaces';
import { Reveal } from '../../../shared/components/motion';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';

const emptyStates: Record<Exclude<PagesSection, 'drafts'>, { title: string; hint: string; icon: IconName }> = {
  pages: { title: 'No pages yet', hint: 'Pages hold notes, checklists, tables and anything else you write.', icon: 'file' },
  'quick-notes': { title: 'No quick notes yet', hint: 'Quick notes are for one-off jots. Write one here or from Home.', icon: 'file' },
};

interface PagesTreeControls {
  open: Set<string>;
  toggle: (id: string) => void;
  trash: (note: Note) => void;
}

const PagesTreeContext = createContext<PagesTreeControls>(null!);

function CreateButton({ busy, label, large = false, onCreate }: { busy: boolean; label: string; large?: boolean; onCreate: () => void }) {
  return large ? <AddButton disabled={busy} label={label} large onClick={onCreate} primary /> : <Button disabled={busy} icon="plus" label={label} onClick={onCreate} primary />;
}

function TreeNote({ children, depth }: { children: ReactNode; depth: number }) {
  return (
    <li className="pages-tree-note" role="none" style={pageIndent(depth + 1)}>
      {children}
    </li>
  );
}

function TreeLevel({ cursor, depth, parentId, spaceId, writable }: { cursor?: string; depth: number; parentId: string | null; spaceId: string | null; writable: boolean }) {
  const tree = useContext(PagesTreeContext);
  const RowLink = useLink();
  const [more, setMore] = useState(false);
  const listed = useResource<ChildPages>(childPagesPath(spaceId, parentId, cursor), true, { live: ['page-details', 'items', 'spaces'], spaceId: spaceId ?? undefined });
  const reload = listed.reload;
  useEffect(() => onPagesChanged(reload), [reload]);
  const pages = listed.data?.pages.filter((page) => page.kind === 'note') ?? [];

  return (
    <>
      {listed.error && (
        <TreeNote depth={depth}>
          <LoadError compact error={listed.error} onRetry={reload} />
        </TreeNote>
      )}
      {!listed.data && !listed.error && <TreeNote depth={depth}>Loading pages…</TreeNote>}
      {listed.data && pages.length === 0 && !cursor && !listed.data.nextCursor && <TreeNote depth={depth}>{parentId ? 'No pages inside' : 'No pages yet'}</TreeNote>}
      {pages.map((page) => {
        const expanded = page.hasChildren && tree.open.has(page.id);
        return (
          <li key={page.id} role="none">
            <div aria-expanded={page.hasChildren ? expanded : undefined} aria-label={`${noteTitle(page)}, ${noteEdited(page).toLowerCase()}`} aria-level={depth + 1} aria-owns={expanded ? `pages-group-${page.id}` : undefined} className="pages-tree-row" data-href={noteHref(page)} data-tree-id={page.id} role="treeitem" style={pageIndent(depth)} tabIndex={-1}>
              {page.hasChildren && (
                <button aria-hidden="true" className="page-tree-slot page-tree-expand cursor-pointer" onClick={() => tree.toggle(page.id)} tabIndex={-1} type="button">
                  <NoteMark note={page} />
                  <span className="page-tree-chevron">
                    <Icon name="chevron-right" size={16} />
                  </span>
                </button>
              )}
              <RowLink className="flex min-w-0 flex-1 items-center gap-2 py-2 text-ink no-underline" href={noteHref(page)} tabIndex={-1}>
                {!page.hasChildren && (
                  <span className="page-tree-slot">
                    <NoteMark note={page} />
                  </span>
                )}
                <RowText detail={noteEdited(page)} title={<NoteTitle note={page} />} />
              </RowLink>
              <PageActionsMenu note={page} onTrash={writable ? () => tree.trash(page) : undefined} />
            </div>
            {page.hasChildren && (
              <Reveal open={expanded}>
                <ul id={`pages-group-${page.id}`} role="group">
                  <TreeLevel depth={depth + 1} parentId={page.id} spaceId={spaceId} writable={writable} />
                </ul>
              </Reveal>
            )}
          </li>
        );
      })}
      {listed.data?.nextCursor &&
        (more ? (
          <TreeLevel cursor={listed.data.nextCursor} depth={depth} parentId={parentId} spaceId={spaceId} writable={writable} />
        ) : (
          <TreeNote depth={depth}>
            <TextButton label="Load more pages" onClick={() => setMore(true)} />
          </TreeNote>
        ))}
    </>
  );
}

function PagesTree({ firstRun }: { firstRun: ReactNode }) {
  const { spaceId = null, editable } = useCurrentSpace();
  const notes = useResource<Note[]>(notesPath('note', spaceId), true, { live: ['page-details', 'pages', 'items', 'spaces'] });
  const navigate = useNavigate();
  const [open, setOpen] = useState(() => new Set<string>());
  const [inside, setInside] = useState(false);
  const last = useRef<HTMLElement>(null);
  const moveToTrash = useMovePageToTrash(announcePagesChanged, announcePagesChanged);

  function toggle(id: string) {
    setOpen((current) => {
      const next = new Set(current);
      if (!next.delete(id)) next.add(id);
      return next;
    });
  }

  function navigateTree(event: KeyboardEvent<HTMLUListElement>) {
    const item = event.target as HTMLElement;
    if (item.getAttribute('role') !== 'treeitem') return;
    const items = [...event.currentTarget.querySelectorAll<HTMLElement>('[role="treeitem"]')].filter((candidate) => !candidate.closest('[inert]'));
    const index = items.indexOf(item);
    const id = item.dataset.treeId!;
    const expanded = item.getAttribute('aria-expanded') === 'true';
    const parentOf = (candidate?: HTMLElement) => candidate?.parentElement?.parentElement?.closest('li')?.querySelector<HTMLElement>(':scope > [role="treeitem"]');
    const focus = (target?: HTMLElement | null) => {
      event.preventDefault();
      target?.focus();
    };
    if (event.key === 'ArrowDown') focus(items[index + 1]);
    else if (event.key === 'ArrowUp') focus(items[index - 1]);
    else if (event.key === 'Home') focus(items[0]);
    else if (event.key === 'End') focus(items.at(-1));
    else if (event.key === 'ArrowRight') {
      event.preventDefault();
      if (!item.hasAttribute('aria-expanded')) return;
      if (!expanded) toggle(id);
      else if (parentOf(items[index + 1]) === item) items[index + 1]!.focus();
    } else if (event.key === 'ArrowLeft') {
      event.preventDefault();
      if (expanded) toggle(id);
      else parentOf(item)?.focus();
    } else if (event.key === 'Enter') {
      event.preventDefault();
      if (item.dataset.href) navigate(item.dataset.href);
      else toggle(id);
    }
  }

  if (!notes.data && !notes.error) return <RowsSkeleton lead={<IconSkeleton />} rows={4} />;
  if (notes.data?.length === 0) {
    return (
      <Empty action={firstRun} icon={emptyStates.pages.icon} title={emptyStates.pages.title} variant="page">
        {emptyStates.pages.hint}
      </Empty>
    );
  }
  return (
    <PagesTreeContext value={{ open, toggle, trash: (note) => moveToTrash(note, 0) }}>
      <ul
        aria-label="Pages"
        className="pages-tree"
        onBlur={(event) => {
          if (!event.currentTarget.contains(event.relatedTarget)) setInside(false);
        }}
        onFocus={(event) => {
          setInside(true);
          if (event.target.getAttribute('role') === 'treeitem') last.current = event.target;
          if (event.target !== event.currentTarget) return;
          (last.current?.isConnected ? last.current : event.currentTarget.querySelector<HTMLElement>('[role="treeitem"]'))?.focus();
        }}
        onKeyDown={navigateTree}
        role="tree"
        tabIndex={inside ? -1 : 0}
      >
        <TreeLevel depth={0} key={spaceId ?? 'account'} parentId={null} spaceId={spaceId} writable={editable} />
      </ul>
    </PagesTreeContext>
  );
}

function PageSearch({ query }: { query: string }) {
  const { spaceId } = useCurrentSpace();
  const listed = useResource<Note[]>(notesPath('note', spaceId), true, { live: ['page-details', 'pages', 'items', 'spaces'] });
  const text = query.trim().toLocaleLowerCase();
  const found = listed.data?.filter((note) => noteTitle(note).toLocaleLowerCase().includes(text)) ?? [];
  if (listed.error) return <LoadError error={listed.error} onRetry={listed.reload} />;
  if (!listed.data) return <RowsSkeleton lead={<IconSkeleton />} rows={3} />;
  if (found.length === 0) return <Empty title="No pages match">Try another word from the page title.</Empty>;
  return (
    <ul aria-label="Matching pages" className="panel-rows">
      {found.map((note) => (
        <ListRow
          href={noteHref(note)}
          key={note.id}
          lead={<NoteMark note={note} />}
          meta={noteEdited(note)}
          title={<NoteTitle note={note} />}
        />
      ))}
    </ul>
  );
}

function NoteList({ firstRun, section }: { firstRun: ReactNode; section: 'quick-notes' }) {
  const { spaceId } = useCurrentSpace();
  const canTrash = useCanTrash();
  const listed = useResource<Note[]>(notesPath(section === 'quick-notes' ? 'quick' : 'note', spaceId), true, { live: ['page-details', 'pages', 'items', 'spaces'] });
  const pages = listed.data ?? [];
  const moveToTrash = useMovePageToTrash(listed.reload, listed.reload);
  const empty = emptyStates[section];
  const [pageRows] = useRememberedShape(`pages-${section}`, listed.data && [pages.length], [4]);

  function rows(parentId: string | null, depth: number): ReactNode[] {
    const level = nestedUnder(pages, parentId);
    return (parentId ? level.sort((a, b) => a.position - b.position) : level).flatMap((note) => [
      <ListRow
        className={depth ? 'ps-12' : ''}
        href={noteHref(note)}
        key={note.id}
        lead={<NoteMark note={note} />}
        meta={noteEdited(note)}
        title={<NoteTitle note={note} />}
        trail={<PageActionsMenu note={note} onTrash={canTrash(note) ? () => moveToTrash(note, nestedUnder(pages, note.id).length) : undefined} />}
      />,
      ...rows(note.id, depth + 1),
    ]);
  }

  if (listed.error) return <LoadError error={listed.error} onRetry={listed.reload} />;
  if (!listed.data) {
    return (
      <Placeholder label="Loading your pages">
        {pageRows ? (
          <RowsSkeleton lead={<IconSkeleton />} rows={pageRows} />
        ) : (
          <Empty action={firstRun} icon={empty.icon} loading title={empty.title} variant="page">
            {empty.hint}
          </Empty>
        )}
      </Placeholder>
    );
  }
  if (pages.length === 0) {
    return (
      <Empty action={firstRun} icon={empty.icon} title={empty.title} variant="page">
        {empty.hint}
      </Empty>
    );
  }
  return <ul className="panel-rows">{rows(null, 0)}</ul>;
}

export function PagesIndex({ section }: { section: PagesSection }) {
  const auth = useAuth();
  const navigate = useNavigate();
  const { spaceId = null, editable } = useCurrentSpace();
  const creating = useAction();
  const [importing, setImporting] = useState(false);
  const [query, setQuery] = useState('');

  function create(body: { quick?: true }, noun: string) {
    void creating.run(async () => {
      const created = await auth.request<Note>(homePath(spaceId, 'notes'), { method: 'POST', body: JSON.stringify(body) });
      navigate(noteHref(created));
      return '';
    }, `Could not create the ${noun}`);
  }

  function primary(large: boolean) {
    if (section === 'quick-notes') return <CreateButton busy={creating.busy} label="New quick note" large={large} onCreate={() => create({ quick: true }, 'quick note')} />;
    return <CreateButton busy={creating.busy} label="New page" large={large} onCreate={() => create({}, 'page')} />;
  }

  const firstRun = editable && primary(false);

  return (
    <Page
      actions={
        editable && (
          <>
            <ActionsMenu items={[{ label: 'Import pages', onSelect: () => setImporting(true) }]} name="pages" />
            {primary(true)}
          </>
        )
      }
      tabs={useSectionTabs('pages')}
      title="Pages"
      toolbar={
        section === 'pages' && (
          <SearchField label="Search pages" onChange={setQuery} value={query} />
        )
      }
    >
      {importing && <ImportPages onClose={() => setImporting(false)} onDone={announcePagesChanged} spaceId={spaceId} />}
      {section === 'drafts' ? <Drafts kind="note" /> : section === 'quick-notes' ? <NoteList firstRun={firstRun} section={section} /> : query.trim() ? <PageSearch query={query} /> : <PagesTree firstRun={firstRun} />}
    </Page>
  );
}
