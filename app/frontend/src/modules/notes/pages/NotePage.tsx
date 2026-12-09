import { Fragment, lazy, Suspense, useCallback, useEffect, useRef, useState, type ReactNode } from 'react';
import { Navigate, useLocation, useNavigate, useParams } from 'react-router';
import { ConfirmDialog, Icon, IconButton, LinesSkeleton, LoadError, NestedMenu, Skeleton, useMediaQuery, type NestedMenuItem } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { saveBlob, uploadFile } from '../../files/files';
import { readBlob } from '../../../shared/api/api';
import { FileSourceContext } from '../../files/file-source';
import { AltTextDialog } from '../editor/AltTextDialog';
import { WatchButton } from '../../../shared/components/WatchButton';
import { CommentsButton, CommentsPanel } from '../../../shared/components/CommentsPanel';
import { CommitInput } from '../../../shared/components/CommitInput';
import { CrashBoundary } from '../../../shared/components/CrashBoundary';
import { DatabaseView } from '../database/DatabaseView';
import { PropertyField } from '../database/PropertyField';
import { IconPicker } from '../../../shared/components/IconPicker';
import { useMovePageToTrash } from '../components/MovePageToTrash';
import { NoteComments, type QuotedBlock } from '../components/NoteComments';
import { NoteHistory } from '../components/NoteHistory';
import type { EditorTools } from '../editor/NoteEditor';
import { pageMarkdown } from '../page-markdown';
import { DetailState, useDocumentTitle } from '../../../shared/components/Page';
import { ShareLinks } from '../../sharing/components/ShareLinks';
import { IconButtonSkeleton, rowsOf, SkeletonLine } from '../../../shared/components/Skeletons';
import { TrashedBanner } from '../components/TrashedBanner';
import { useInArea } from '../../../shared/navigation/navigation';
import { usePageNavigation } from '../page-navigation';
import { addressOf, announcePagesChanged, childPagesPath, noteAddress, noteArea, noteHref, noteParent, noteTitle, pageHref, pageNoun, type ChildPages, type Note, type NoteDetails, type PropertyValues } from '../notes';
import { useAllSpaces, type Member } from '../../spaces/spaces';
import { useAction } from '../../../shared/api/useAction';
import { useLiveRefresh, useResource } from '../../../shared/api/useResource';

const NoteEditor = lazy(() => import('../editor/NoteEditor'));

function TrashedText({ noteId }: { noteId: string }) {
  const content = useResource<{ text: string }>(`/notes/${noteId}/content`, true);
  if (content.error) return <LoadError error={content.error} onRetry={content.reload} />;
  if (!content.data) return <LinesSkeleton label="Loading the page" lines={6} />;
  return <p className="m-0 whitespace-pre-wrap break-words text-body text-ink">{content.data.text || 'This page is empty.'}</p>;
}

function PageCover({ actions, cover, load }: { actions?: ReactNode; cover: { id: string; alt: string }; load: (fileId: string) => Promise<Blob> }) {
  const [url, setUrl] = useState('');
  useEffect(() => {
    let created = '';
    let current = true;
    void load(cover.id)
      .then((blob) => {
        if (!current) return;
        created = URL.createObjectURL(blob);
        setUrl(created);
      })
      .catch(() => setUrl(''));
    return () => {
      current = false;
      if (created) URL.revokeObjectURL(created);
    };
  }, [cover.id, load]);
  return (
    <div className="page-cover">
      {url && <img alt={cover.alt} src={url} />}
      {actions && <div className="page-cover-actions">{actions}</div>}
    </div>
  );
}

function TitleField({ children }: { children: ReactNode }) {
  const frame = useRef(0);
  const input = (field: HTMLElement) => field.querySelector('input');
  return (
    <div
      className="note-title-field"
      onMouseEnter={(event) => {
        const title = input(event.currentTarget);
        const end = title ? title.scrollWidth - title.clientWidth : 0;
        if (!title || end <= 0 || document.activeElement === title || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
        let from = 0;
        const step = (now: number) => {
          from ||= now - title.scrollLeft / 0.09;
          title.scrollLeft = Math.min(end, (now - from) * 0.09);
          if (title.scrollLeft < end) frame.current = window.requestAnimationFrame(step);
        };
        window.cancelAnimationFrame(frame.current);
        frame.current = window.setTimeout(() => (frame.current = window.requestAnimationFrame(step)), 400);
      }}
      onMouseLeave={(event) => {
        window.clearTimeout(frame.current);
        window.cancelAnimationFrame(frame.current);
        const title = input(event.currentTarget);
        if (title && document.activeElement !== title) title.scrollLeft = 0;
      }}
    >
      {children}
    </div>
  );
}

export function NotePage() {
  const { id: address = '' } = useParams();
  const [, setCurrentPage] = usePageNavigation();
  const auth = useAuth();
  const spaces = useAllSpaces();
  const navigate = useNavigate();
  const location = useLocation();
  const note = useResource<NoteDetails>(`/notes/${address}`, true);
  const loaded = note.data && addressOf(note.data, address) ? note.data : undefined;
  const id = loaded?.id ?? address;
  const loadFile = useCallback((fileId: string) => auth.request<Blob>(`/notes/${id}/files/${fileId}`, {}, readBlob), [auth.request, id]);
  useLiveRefresh(note.reload, { live: ['page-details', 'items', 'spaces'], itemIds: [id] });
  useLiveRefresh(note.reload, { live: ['page-databases'], itemIds: [id, ...(note.data?.parentId ? [note.data.parentId] : [])], spaceId: note.data?.spaceId ?? undefined });
  const [quoting, setQuoting] = useState<QuotedBlock & { noteId: string }>();
  const [composing, setComposing] = useState(0);
  const [statusSlot, setStatusSlot] = useState<HTMLElement | null>(null);
  const [describingCover, setDescribingCover] = useState<string>();
  const coverInput = useRef<HTMLInputElement>(null);
  const [commentedBlocks, setCommentedBlocks] = useState<string[]>([]);
  const [thread, setThread] = useState<{ id: string }>();
  const [tools, setTools] = useState<EditorTools>();
  const [panelOpen, setPanelOpen] = useState(false);
  const [threads, setThreads] = useState(0);
  const openThread = useCallback((threadId: string) => {
    setThread({ id: threadId });
    setPanelOpen(true);
  }, []);
  const inside = useResource<ChildPages>(note.data?.spaceId && !note.data.quick && note.data.permissions.spaceRole ? childPagesPath(note.data.spaceId, note.data.id) : null, true, { live: ['page-details', 'items'], spaceId: note.data?.spaceId ?? undefined });
  const members = useResource<Member[]>(
    note.data?.spaceId && note.data.permissions.spaceRole && (note.data.permissions.comment || note.data.row?.properties.some((property) => property.type === 'person')) ? `/spaces/${note.data.spaceId}/members` : null,
    true,
  );
  const { report, run } = useAction();
  const uploading = useAction();
  const touch = useMediaQuery('(hover: none)', { noSsr: true });
  const [open, setOpen] = useState<'share' | 'history' | 'unconvert'>();
  const parent = note.data?.path.at(-1);
  useEffect(() => {
    if (!loaded) return;
    setCurrentPage(loaded);
    return () => setCurrentPage((current) => current?.id === loaded.id ? undefined : current);
  }, [loaded, setCurrentPage]);
  const back = !note.data ? (location.pathname.startsWith('/journal/') ? { to: '/journal', label: 'Journal' } : { to: '/pages', label: 'Pages' }) : parent ? { to: pageHref(noteAddress(parent)), label: noteTitle(parent) } : noteParent(note.data);
  const moveToTrash = useMovePageToTrash(
    () => navigate(back.to),
    (restored) => navigate(noteHref(restored)),
  );
  useInArea(note.data ? noteArea(note.data) : null);
  useDocumentTitle(note.data && noteTitle(note.data));

  if (note.error) return <DetailState back={back} resource={note} thing="Page" />;
  if (!loaded) {
    return (
      <article className="page-enter grid max-w-none gap-8">
        <header className="page-header note-header">
          <div className="page-header-actions">
            {rowsOf(2).map((action) => (
              <IconButtonSkeleton key={action} />
            ))}
          </div>
          <div className="note-title-row">
            <Skeleton className="size-11 shrink-0 rounded-field" />
            <SkeletonLine className="note-title" width="w-72 max-w-full" />
          </div>
        </header>
        <LinesSkeleton label="Loading the page" lines={6} />
      </article>
    );
  }
  const details = loaded;
  if (noteHref(details) !== location.pathname) return <Navigate replace to={`${noteHref(details)}${location.search}${location.hash}`} />;
  const space = spaces.data?.find((candidate) => candidate.id === details.spaceId);
  const children = inside.data?.pages ?? [];
  const pageOnly = !details.quick;
  const owned = details.spaceId === null;
  const decorate = details.permissions.organize || owned;
  const coverable = pageOnly && (details.permissions.organize || (owned && !details.journal));
  const history = pageOnly && details.permissions.history;

  if (details.trashedAt) {
    return (
      <article className="note-page page-enter grid min-w-0 grid-cols-1 gap-8 note-narrow">
        <h1 className="sr-only">{noteTitle(details)}</h1>
        <TrashedBanner details={details} onRestored={note.reload} />
        <p className="note-title m-0">{noteTitle(details)}</p>
        <TrashedText noteId={details.id} />
      </article>
    );
  }

  function quote(block: QuotedBlock) {
    if (quoting && quoting.id !== block.id) tools?.removeComment(quoting.id);
    setQuoting({ ...block, noteId: details.id });
    setPanelOpen(true);
    window.requestAnimationFrame(() =>
      window.requestAnimationFrame(() => document.querySelector(`.comments-panel [data-block-id="${CSS.escape(block.id)}"]`)?.scrollIntoView({ behavior: 'smooth', block: 'center' })),
    );
  }

  function chooseCover(file: File) {
    void uploading.run(async () => {
      const uploaded = await uploadFile(auth.request, details.spaceId, file);
      const saved = await auth.request<Note>(`/notes/${details.id}`, { method: 'PATCH', body: JSON.stringify({ cover: uploaded.id, coverAlt: '' }) });
      note.mutate((current) => ({ ...current, ...saved }));
      setDescribingCover('');
      return '';
    }, 'Could not add the cover image');
  }

  function save(change: Partial<Note> & { expectedTitle?: string; coverAlt?: string }, done: (saved: Note) => string, fallback: string) {
    return run(async () => {
      const saved = await auth.request<Note>(`/notes/${details.id}`, { method: 'PATCH', body: JSON.stringify(change) });
      note.mutate((current) => ({ ...current, ...saved }));
      announcePagesChanged();
      return done(saved);
    }, fallback).then((saved) => {
      if (!saved) note.reload();
      return saved;
    });
  }

  function turnIntoDatabase() {
    const option = (name: string, color: string) => ({ id: crypto.randomUUID(), name, color });
    const status = { id: crypto.randomUUID(), name: 'Status', type: 'select', options: [option('To do', 'gray'), option('Doing', 'blue'), option('Done', 'green')] };
    void run(async () => {
      await auth.request(`/notes/${details.id}/database`, {
        method: 'PUT',
        body: JSON.stringify({ properties: [status, { id: crypto.randomUUID(), name: 'Date', type: 'date' }], view: 'table', groupBy: status.id, expectedRevision: null }),
      });
      note.mutate((current) => ({ ...current, database: true }));
      return `Turned ${noteTitle(details)} into a database.`;
    }, 'Could not turn the page into a database');
  }

  function setValue(propertyId: string, value: unknown, expected: unknown) {
    return run(async () => {
      const saved = await auth.request<{ values: PropertyValues }>(`/notes/${details.id}/properties`, {
        method: 'PATCH',
        body: JSON.stringify({ values: { [propertyId]: value }, expectedValues: { [propertyId]: expected } }),
      });
      note.mutate((current) => ({ ...current, row: current.row && { ...current.row, values: saved.values } }));
      return '';
    }, 'Could not save that').then((saved) => {
      if (!saved) note.reload();
      return saved;
    });
  }

  const add: NestedMenuItem[] = [
    ...(pageOnly && details.permissions.organize && !details.database && tools?.addPage ? [{ label: 'Page inside', onSelect: tools.addPage }] : []),
    ...(pageOnly && details.permissions.comment
      ? [{
          label: 'Comment',
          onSelect: () => {
            setComposing(composing + 1);
            setPanelOpen(true);
          },
        }]
      : []),
    ...(coverable && !details.cover ? [{ label: 'Cover image', onSelect: () => coverInput.current?.click() }] : []),
  ];
  const settings: NestedMenuItem[] = [
    ...(details.permissions.organize && details.quick
      ? [{ label: 'Turn into a page', onSelect: () => save({ quick: false }, (saved) => `Turned ${noteTitle(saved)} into a page.`, 'Could not turn the note into a page') }]
      : []),
    ...(details.permissions.organize && pageOnly
      ? [
          { label: details.database ? 'Turn back into a page' : 'Turn into a database', onSelect: () => (details.database ? setOpen('unconvert') : turnIntoDatabase()) },
          {
            label: details.template ? 'Stop using as a template' : 'Use as a template',
            onSelect: () =>
              save(
                { template: !details.template },
                (saved) => (saved.template ? 'New pages in this space can start from this one.' : 'This page is no longer a template.'),
                'Could not change the page',
              ),
          },
        ]
      : []),
    ...(pageOnly && details.editable && !details.database
      ? [{ label: details.narrow ? 'Use full width' : 'Use narrow width', onSelect: () => save({ narrow: !details.narrow }, () => '', 'Could not change the width') }]
      : []),
  ];
  const exported = tools
    ? [{
        label: 'Export',
        items: [
          {
            label: 'Markdown',
            onSelect: () => void run(async () => {
              const doc = tools.document();
              const linked = await Promise.all([...new Set(JSON.stringify(doc).match(/(?<="pageId":")[^"]+/g))].map((id) => auth.request<Note>(`/notes/${id}`).then((page) => [id, noteTitle(page)] as const, () => [id, 'Page'] as const)));
              saveBlob(new Blob([pageMarkdown(doc, { title: noteTitle(details), pageUrl: `${window.location.origin}${noteHref(details)}`, pageTitles: new Map(linked) })], { type: 'text/markdown;charset=utf-8' }), `${noteTitle(details).replace(/[\\/:*?"<>|]+/g, '-')}.md`);
              return '';
            }, `Could not export the ${pageNoun(details)}`),
          },
          { label: 'Print or PDF', onSelect: () => window.print() },
        ],
      }]
    : [];
  const menu: NestedMenuItem[][] = [
    [
      ...(add.length > 0 ? [{ label: 'Add', items: add }] : []),
      ...(settings.length > 0 ? [{ label: 'Page settings', items: settings }] : []),
    ],
    [...exported, ...(history ? [{ label: 'History', onSelect: () => setOpen('history') }] : [])],
    decorate ? [{ label: 'Move to trash', onSelect: () => moveToTrash(details, children.length) }] : [],
  ];

  return (
    <article className={`note-page page-enter grid min-w-0 grid-cols-1 gap-8 ${details.quick || (details.narrow && !details.database) ? 'note-narrow' : 'max-w-none'} ${details.database ? 'database-page' : ''}`}>
      <h1 className="sr-only">{noteTitle(details)}</h1>
      {coverable && (
        <input
          accept="image/jpeg,image/png,image/gif,image/webp"
          className="hidden"
          onChange={(event) => {
            const file = event.currentTarget.files?.[0];
            event.currentTarget.value = '';
            if (file) chooseCover(file);
          }}
          ref={coverInput}
          tabIndex={-1}
          type="file"
        />
      )}
      {details.cover && pageOnly && (
        <PageCover
          actions={
            coverable && (
              <>
                <IconButton disabled={uploading.busy} icon="upload" label="Change the cover" onClick={() => coverInput.current?.click()} />
                <IconButton icon="pencil" label="Describe the cover" onClick={() => setDescribingCover(details.cover!.alt)} />
                <IconButton icon="trash" label="Remove the cover" onClick={() => save({ cover: null }, () => '', 'Could not remove the cover image')} />
              </>
            )
          }
          cover={details.cover}
          load={loadFile}
        />
      )}
      <header className="page-header note-header">
        <div className="page-header-actions">
          <div className="note-status" ref={setStatusSlot} />
          {details.spaceId && <WatchButton itemId={details.id} />}
          {pageOnly && (!owned || details.permissions.comment) && <CommentsButton count={threads} onClick={() => setPanelOpen(!panelOpen)} open={panelOpen} />}
          {details.permissions.share && <IconButton icon="link" label="Share" onClick={() => setOpen('share')} />}
          {menu.flat().length > 0 && <NestedMenu items={menu} label={`${noteTitle(details)} actions`} trigger={<Icon name="more" size={18} />} triggerClassName="toolbar-button page-menu-button" triggerLabel={`Actions for ${noteTitle(details)}`} />}
        </div>
        {pageOnly && details.editable && (!details.icon || (coverable && !details.cover)) && (
          <div className="note-title-extras">
            {!details.icon && (
              <IconPicker
                empty={
                  <>
                    <Icon name="plus" size={14} />
                    Add icon
                  </>
                }
                emptyClassName="note-title-extra"
                icon={null}
                onPick={(icon) => save({ icon }, () => '', 'Could not change the icon')}
              />
            )}
            {coverable && !details.cover && (
              <button className="note-title-extra" disabled={uploading.busy} onClick={() => coverInput.current?.click()} type="button">
                <Icon name="upload" size={14} />
                Add cover
              </button>
            )}
          </div>
        )}
        <div className="note-title-row">
          {details.icon && !details.quick && (details.editable ? <IconPicker icon={details.icon} onPick={(icon) => save({ icon }, () => '', 'Could not change the icon')} /> : <span className="page-icon">{details.icon}</span>)}
          <TitleField>
            <CommitInput
              autoFocus={details.editable && !details.title}
              className="note-title"
              key={details.id}
              label={details.quick ? 'Note title' : 'Page title'}
              maxLength={200}
              multiline={touch}
              onCommit={(title, expectedTitle) => save({ title, expectedTitle }, () => '', `Could not rename the ${pageNoun(details)}`)}
              onEnter={(input) => input.closest('article')?.querySelector<HTMLElement>('.note-content')?.focus()}
              placeholder="Untitled"
              readOnly={!details.editable}
              value={details.title}
            />
          </TitleField>
        </div>
      </header>
      {uploading.busy && <p className="m-0 text-small text-muted" role="status">Uploading the cover…</p>}
      {note.refreshError && <LoadError compact error={note.refreshError} onRetry={note.reload} />}
      {details.row && details.row.properties.length > 0 && (
        <dl aria-label="Properties" className="m-0 grid min-w-0 grid-cols-1 items-center gap-x-4 gap-y-1 text-body sm:grid-cols-[minmax(6rem,10rem)_minmax(0,1fr)]">
          {details.row.properties.map((property) => (
            <Fragment key={property.id}>
              <dt className="min-w-0 wrap-anywhere text-muted">{property.name}</dt>
              <dd className="m-0 min-w-0 max-sm:mb-3">
                <PropertyField
                  editable={details.editable && (property.type !== 'person' || Boolean(details.permissions.spaceRole))}
                  members={members.data}
                  onChange={(value, expected) => setValue(property.id, value, expected)}
                  property={property}
                  value={details.row!.values[property.id]}
                />
              </dd>
            </Fragment>
          ))}
        </dl>
      )}
      <div className="note-body">
        <CrashBoundary label="The editor"><FileSourceContext value={loadFile}><Suspense fallback={<LinesSkeleton label="Loading the editor" lines={6} />}>
          <NoteEditor
            commentedBlocks={commentedBlocks}
            editable={details.editable}
            key={details.id}
            noteId={details.id}
            onComment={details.quick || !details.permissions.comment ? undefined : quote}
            onThread={openThread}
            onTools={setTools}
            peopleSpaceId={details.permissions.spaceRole ? (details.spaceId ?? undefined) : undefined}
            quick={details.quick}
            spaceId={owned ? null : details.permissions.organize ? details.spaceId : ''}
            statusSlot={statusSlot ?? undefined}
          />
        </Suspense></FileSourceContext></CrashBoundary>
        {!details.quick && (!owned || details.permissions.comment) && (
          <CommentsPanel docked onClose={() => setPanelOpen(false)} open={panelOpen}>
            <CrashBoundary compact label="Comments">
            <NoteComments
              commentable={details.permissions.comment}
              composing={composing}
              editable={details.editable}
              focused={thread}
              key={`comments-${details.id}`}
              noteId={details.id}
              onAnchorDropped={tools?.removeComment}
              onBlocks={setCommentedBlocks}
              onCount={setThreads}
              onQuoteDone={() => setQuoting(undefined)}
              owner={space?.role === 'owner'}
              people={members.data}
              quoting={quoting?.noteId === details.id ? quoting : undefined}
            />
            </CrashBoundary>
          </CommentsPanel>
        )}
      </div>
      {details.database && <CrashBoundary compact label="The database"><DatabaseView editable={details.permissions.organize} key={details.id} noteId={details.id} spaceId={details.spaceId} /></CrashBoundary>}
      {describingCover !== undefined && details.cover && (
        <AltTextDialog initial={describingCover} onClose={() => setDescribingCover(undefined)} onSave={(alt) => void save({ coverAlt: alt }, () => '', 'Could not describe the cover image')} />
      )}
      {open === 'unconvert' && (
        <ConfirmDialog
          busyLabel="Turning back…"
          confirmLabel="Turn back into a page"
          errorFallback="Could not change the page"
          onClose={() => setOpen(undefined)}
          onConfirm={async () => {
            await auth.request(`/notes/${details.id}/database`, { method: 'DELETE' });
            note.mutate((current) => ({ ...current, database: false }));
            report(`Turned ${noteTitle(details)} back into a page.`);
          }}
          title="Turn back into a page?"
          tone="danger"
        >
          The pages inside stay, but the values of their properties are deleted.
        </ConfirmDialog>
      )}
      {open === 'share' && <ShareLinks editLinks itemId={details.id} noun={pageNoun(details)} onClose={() => setOpen(undefined)} page={noteHref(details)} spaceId={details.spaceId} />}
      {open === 'history' && <CrashBoundary compact label="History"><NoteHistory editable={details.editable} noteId={details.id} onClose={() => setOpen(undefined)} /></CrashBoundary>}
    </article>
  );
}
