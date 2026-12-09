import { createContext, useContext, useEffect, useState, type CSSProperties, type DragEvent, type ReactNode } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { Icon, TextButton, useLink } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { Reveal } from '../../../shared/components/motion';
import { childPagesPath, noteHref, noteTitle, onPagesChanged, type ChildPages, type Note } from '../notes';
import { usePageNavigation } from '../page-navigation';
import { homePath, spaceHref, useAllSpaces } from '../../spaces/spaces';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { NoteMark, NoteTitle } from './NoteMark';

type Place = 'before' | 'inside' | 'after';
type Move = { parentId: string | null } | { relativeTo: string; placement: 'before' | 'after' };
type Target = { id: string; place: Place; expandable?: boolean };

export interface TreeControls {
  open: Set<string>;
  reveal?: { spaceId: string | null; path: string[] };
  dragged?: Note;
  target?: Target;
  busy: boolean;
  toggle(id: string, open?: boolean): void;
  move(note: Note, change: Move): void;
  create(spaceId: string | null, kind: 'note' | 'board' | 'task'): void;
  drag(note?: Note): void;
  aim(target?: Target): void;
}

const TreeContext = createContext<TreeControls>(null!);
const openKey = 'strata-navigation-open';
const indentOf = (depth: number) => `${0.75 + Math.min(depth, 8) * 0.875}rem`;

export const useTree = () => useContext(TreeContext);

function readOpen(key: string) {
  try {
    return new Set<string>(JSON.parse(localStorage.getItem(key) ?? '[]') as string[]);
  } catch {
    return new Set<string>();
  }
}

function placeFor(event: DragEvent<HTMLElement>): Place {
  const box = event.currentTarget.getBoundingClientRect();
  const share = (event.clientY - box.top) / box.height;
  if (share < 0.25) return 'before';
  if (share > 0.75) return 'after';
  return 'inside';
}

function TreeLabel({ children }: { children: ReactNode }) {
  return <span className="min-w-0 flex-1 truncate">{children}</span>;
}

export function TreeBranch({ spaceId, parentId, depth, kind = 'note', writable, cursor, searching = true }: { spaceId: string | null; parentId: string | null; depth: number; kind?: 'note' | 'board'; writable: boolean; cursor?: string; searching?: boolean }) {
  const tree = useContext(TreeContext);
  const RowLink = useLink();
  const { pathname } = useLocation();
  const [more, setMore] = useState(false);
  const listed = useResource<ChildPages>(childPagesPath(spaceId, parentId, cursor, kind), true, { live: ['page-details', 'pages', 'items', 'spaces'], spaceId: spaceId ?? undefined });
  const reload = listed.reload;
  useEffect(() => onPagesChanged(reload), [reload]);
  const parentIndex = tree.reveal?.path.indexOf(parentId ?? '') ?? -1;
  const wanted = kind === 'note' && tree.reveal?.spaceId === spaceId && (parentId === null || parentIndex >= 0) ? tree.reveal.path[parentIndex + 1] : undefined;
  const seeking = Boolean(searching && wanted && !listed.data?.pages.some((note) => note.id === wanted));
  const indent = indentOf(depth);
  const sortable = writable && kind === 'note';
  const nouns = kind === 'board' ? 'boards' : 'pages';

  return (
    <>
      {(listed.error || listed.refreshError) && <TextButton label={`Retry loading ${nouns}`} onClick={reload} />}
      {listed.loading && (
        <p className="m-0 text-small text-muted" role="status" style={{ paddingLeft: indent }}>
          Loading {nouns}…
        </p>
      )}
      {listed.data?.pages.map((note) => {
        const expanded = tree.open.has(note.id);
        const title = noteTitle(note);
        return (
          <div key={note.id}>
            <div
              className="page-tree-row"
              data-dragging={tree.dragged?.id === note.id || undefined}
              data-drop={tree.target?.id === note.id ? tree.target.place : undefined}
              draggable={sortable}
              onDragEnd={() => {
                tree.drag();
                tree.aim();
              }}
              onDragOver={(event) => {
                if (!sortable || !tree.dragged || tree.dragged.spaceId !== spaceId || tree.dragged.id === note.id) return;
                event.preventDefault();
                event.dataTransfer.dropEffect = 'move';
                tree.aim({ id: note.id, place: placeFor(event), expandable: note.hasChildren && !expanded });
              }}
              onDragStart={(event) => {
                event.dataTransfer.effectAllowed = 'move';
                event.dataTransfer.setData('text/plain', note.id);
                tree.drag(note);
              }}
              onDrop={(event) => {
                event.preventDefault();
                if (sortable && tree.dragged && tree.dragged.id !== note.id && tree.dragged.spaceId === spaceId) {
                  const place = placeFor(event);
                  tree.move(tree.dragged, place === 'inside' ? { parentId: note.id } : { relativeTo: note.id, placement: place });
                }
                tree.drag();
                tree.aim();
              }}
              style={{ paddingLeft: indent, '--drop-indent': indent } as CSSProperties}
            >
              {note.hasChildren && (
                <button aria-expanded={expanded} aria-label={expanded ? `Collapse ${title}` : `Expand ${title}`} className="page-tree-slot page-tree-expand cursor-pointer" onClick={() => tree.toggle(note.id)} type="button">
                  <NoteMark note={note} />
                  <span aria-hidden="true" className="page-tree-chevron">
                    <Icon name="chevron-right" size={16} />
                  </span>
                </button>
              )}
              <RowLink aria-current={pathname === noteHref(note) ? 'page' : undefined} className="page-tree-link" draggable={false} href={noteHref(note)} title={note.draft ? `${title} (draft)` : title}>
                {!note.hasChildren && (
                  <span className="page-tree-slot">
                    <NoteMark note={note} />
                  </span>
                )}
                <TreeLabel>
                  <NoteTitle note={note} />
                </TreeLabel>
              </RowLink>
            </div>
            {note.hasChildren && (
              <Reveal open={expanded}>
                <TreeBranch depth={depth + 1} kind={kind} parentId={note.id} spaceId={spaceId} writable={writable} />
              </Reveal>
            )}
          </div>
        );
      })}
      {listed.data?.pages.length === 0 && !listed.error && (
        <p className="m-0 text-small text-faint" style={{ paddingLeft: indent }}>
          {parentId ? 'No pages inside' : `No ${nouns} yet`}
        </p>
      )}
      {listed.data?.nextCursor &&
        (more || seeking ? (
          <TreeBranch cursor={listed.data.nextCursor} depth={depth} key={listed.data.nextCursor} kind={kind} parentId={parentId} searching={seeking} spaceId={spaceId} writable={writable} />
        ) : (
          <TextButton label={`Load more ${nouns}`} onClick={() => setMore(true)} />
        ))}
    </>
  );
}

export function TreeProvider({ children }: { children: ReactNode }) {
  const auth = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const [currentPage] = usePageNavigation();
  const spaces = useAllSpaces();
  const action = useAction();
  const key = `${openKey}:${auth.user?.id ?? ''}`;
  const [open, setOpen] = useState(() => readOpen(key));
  const [dragged, setDragged] = useState<Note>();
  const [target, setTarget] = useState<Target>();
  const reveal =
    currentPage && pathname === noteHref(currentPage) && !currentPage.quick && !currentPage.template
      ? { spaceId: currentPage.spaceId, path: [...currentPage.path.map((page) => page.id), currentPage.id] }
      : undefined;
  const revealKey = reveal ? `${reveal.spaceId ?? ''}|${currentPage!.kind}|${reveal.path.join('|')}` : '';

  useEffect(() => {
    if (!revealKey) return;
    const [spaceId, kind, ...path] = revealKey.split('|');
    const groups = spaceId ? [`space:${spaceId}`, `space:${spaceId}:${kind === 'board' ? 'boards' : 'pages'}`] : ['pages'];
    setOpen((current) => new Set([...current, ...groups, ...path.slice(0, -1)]));
  }, [revealKey]);

  useEffect(() => {
    if (!target?.expandable || target.place !== 'inside') return;
    const timer = window.setTimeout(() => toggle(target.id, true), 700);
    return () => window.clearTimeout(timer);
  }, [target]);

  function toggle(id: string, opened?: boolean) {
    setOpen((current) => {
      if ((opened ?? !current.has(id)) === current.has(id)) return current;
      const next = new Set(current);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      try {
        localStorage.setItem(key, JSON.stringify([...next]));
      } catch (error) {
        if (!(error instanceof DOMException)) throw error;
      }
      return next;
    });
  }

  const tree: TreeControls = {
    open,
    reveal,
    dragged,
    target,
    busy: action.busy,
    toggle,
    drag: setDragged,
    aim: (next) => setTarget((current) => (current?.id === next?.id && current?.place === next?.place ? current : next)),
    move: (note, change) => {
      if (action.busy) return;
      void action.run(async () => {
        const saved = await auth.request<Note>(`/notes/${note.id}`, { method: 'PATCH', body: JSON.stringify(change) });
        if (saved.parentId) toggle(saved.parentId, true);
        return '';
      }, 'Could not move the page');
    },
    create: (spaceId, kind) => {
      const space = spaces.data?.find((candidate) => candidate.id === spaceId);
      if (kind === 'task') {
        if (space) navigate(`${spaceHref(space, 'tasks')}?new=task`);
        return;
      }
      void action.run(async () => {
        const created = await auth.request<Note>(homePath(spaceId, 'notes'), { method: 'POST', body: JSON.stringify(kind === 'board' ? { board: true } : {}) });
        toggle(spaceId ? `space:${spaceId}:${kind === 'board' ? 'boards' : 'pages'}` : 'pages', true);
        navigate(noteHref(created));
        return '';
      }, kind === 'board' ? 'Could not add the board' : 'Could not add the page');
    },
  };

  return <TreeContext.Provider value={tree}>{children}</TreeContext.Provider>;
}
