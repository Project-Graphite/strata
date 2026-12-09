import { useNavigate, useSearchParams } from 'react-router';
import { ActionsMenu, Empty, FilterMenu, LoadError, Pagination, Placeholder, TagChip, type MenuItem } from '../../../ui';
import { readBlob, type Page } from '../../../shared/api/api';
import { useAuth } from '../../../shared/session/auth';
import { fileSize, saveBlob, uploadFiles } from '../../files/files';
import { spaceHref, type Item, type Tag } from '../spaces';
import { capitalised, formatMoment } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { ItemList, ItemRowsSkeleton, itemsShape } from '../components/ItemList';
import { useSpace } from './SpaceLayout';
import { FileButton } from '../../../shared/components/FileButton';
import { Toolbar, usePagePrimary } from '../../../shared/components/Page';
import { useRememberedShape } from '../../../shared/components/Skeletons';

export function SpaceItems() {
  const auth = useAuth();
  const space = useSpace();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const page = Number(params.get('page')) || 1;
  const archived = params.get('archived') === 'true';
  const tag = params.get('tag');
  const filters = `${archived ? '&archived=true' : ''}${tag ? `&tag=${encodeURIComponent(tag)}` : ''}`;
  const items = useResource<Page<Item>>(`/spaces/${space.id}/items?page=${page}${filters}`, true);
  const tags = useResource<Tag[]>(tag ? `/spaces/${space.id}/tags` : null, true);
  const action = useAction();
  const uploading = useAction();
  const base = spaceHref(space, 'items');
  const editable = space.role !== 'viewer';
  const tagName = tags.data?.find((shown) => shown.id === tag)?.name ?? 'Tag';
  usePagePrimary(editable && !archived && <FileButton busy={uploading.busy} label={uploading.busy ? 'Uploading…' : 'Upload files'} large multiple onFiles={upload} primary />);
  const shape = useRememberedShape(`space-items-${space.id}${filters}`, items.data && itemsShape(items.data.results), [4, 0, 0]);
  const empty = tag
    ? { title: `Nothing ${archived ? 'archived' : 'here'} is tagged ${tagName}`, hint: 'Remove the tag to see everything else.', variant: 'filtered' as const }
    : archived
      ? { title: 'Nothing archived yet', hint: 'Things you archive in this space wait here.' }
      : { title: 'Nothing here yet', hint: 'Pages, tasks, files and everything else you add to this space show up here.' };
  const link = (next: { archived?: boolean; tag?: null; page?: number }) => {
    const query = new URLSearchParams();
    if (next.archived ?? archived) query.set('archived', 'true');
    if (tag && next.tag !== null) query.set('tag', tag);
    if (next.page && next.page > 1) query.set('page', String(next.page));
    return `${base}${query.size ? `?${query}` : ''}`;
  };

  function upload(files: File[]) {
    void uploading.run(async () => {
      const message = await uploadFiles(auth.request, space.id, files);
      items.reload();
      return message;
    }, 'Could not upload those files');
  }

  function actionsFor(item: Item): MenuItem[][] {
    return [
      item.file
        ? [
            {
              label: 'Download',
              onSelect: () =>
                void action.run(async () => {
                  saveBlob(await auth.request<Blob>(`/files/${item.id}`, {}, readBlob), item.title);
                  return '';
                }, 'Could not download that file'),
            },
          ]
        : [],
      editable
        ? [
            {
              label: 'Move to trash',
              onSelect: () =>
                void action.run(async () => {
                  await auth.request(`/items/${item.id}/trash`, { method: 'POST' });
                  items.reload();
                  return {
                    message: `Moved ${item.title || 'Untitled'} to the trash.`,
                    undo: async () => {
                      await auth.request(`/items/${item.id}/restore`, { method: 'POST' });
                      items.reload();
                      return '';
                    },
                  };
                }, 'Could not move that to the trash'),
            },
          ]
        : [],
    ];
  }

  return (
    <>
      <Toolbar>
        <FilterMenu
          groups={[
            {
              label: 'Show',
              options: [
                { active: !archived, href: link({ archived: false }), label: 'Current' },
                { active: archived, href: link({ archived: true }), label: 'Archived' },
              ],
            },
          ]}
          label="Filter items"
        >
          {tag && <TagChip href={link({ tag: null })} label={tagName} onRemove={() => navigate(link({ tag: null }))} />}
        </FilterMenu>
      </Toolbar>
      {items.error ? (
        <LoadError error={items.error} onRetry={items.reload} />
      ) : !items.data ? (
        <Placeholder label="Loading the items in this space">
          {shape[0] ? (
            <ItemRowsSkeleton shape={shape} />
          ) : (
            <Empty loading title={empty.title} variant={empty.variant}>
              {empty.hint}
            </Empty>
          )}
        </Placeholder>
      ) : items.data.results.length === 0 ? (
        <Empty title={empty.title} variant={empty.variant}>{empty.hint}</Empty>
      ) : (
        <>
          <ItemList
            actions={(item) => {
              const menu = actionsFor(item);
              return menu.flat().length > 0 && <ActionsMenu items={menu} name={item.title || 'Untitled'} />;
            }}
            detail={(item) => capitalised([item.file && fileSize(item.file.sizeBytes), `updated ${formatMoment(item.updatedAt)}`].filter(Boolean).join(' · '))}
            items={items.data.results}
          />
          <Pagination page={items.data.page} pageHref={(next) => link({ page: next })} totalPages={items.data.totalPages} />
        </>
      )}
    </>
  );
}
