import { useState } from 'react';
import { Button, Card, Dialog, DialogActions, Hint, ListRow, LoadError, Placeholder } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { capitalised, formatMoment } from '../../../shared/lib/time';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { HintSkeleton, RowsSkeleton, SkeletonLine, useRememberedShape } from '../../../shared/components/Skeletons';

interface Version {
  id: string;
  createdAt: string;
  createdBy: string | null;
}

export function NoteHistory({ editable, noteId, noun = 'page', onClose }: { editable: boolean; noteId: string; noun?: string; onClose: () => void }) {
  const auth = useAuth();
  const versions = useResource<Version[]>(`/notes/${noteId}/versions`, true);
  const [chosen, setChosen] = useState<string>();
  const preview = useResource<{ id: string; text: string }>(chosen ? `/notes/${noteId}/versions/${chosen}` : null, true);
  const restoring = useAction();
  const [rows] = useRememberedShape('note-history', versions.data && [versions.data.length], [3]);

  return (
    <Dialog onClose={onClose} title={`${capitalised(noun)} history`}>
      <div className="mt-5 grid gap-4">
        {versions.error ? (
          <LoadError error={versions.error} onRetry={versions.reload} />
        ) : !versions.data ? (
          <Placeholder label="Loading the history">
            {rows ? (
              <RowsSkeleton rows={rows} />
            ) : (
              <HintSkeleton />
            )}
          </Placeholder>
        ) : versions.data.length === 0 ? (
          <Hint>No earlier versions yet.</Hint>
        ) : (
          <>
            <ul className="panel-rows max-h-56 overflow-y-auto">
              {versions.data.map((version) => (
                <ListRow
                  key={version.id}
                  meta={version.createdBy ?? 'Someone'}
                  onClick={() => setChosen(version.id)}
                  selected={chosen === version.id}
                  title={capitalised(formatMoment(version.createdAt))}
                />
              ))}
            </ul>
            {chosen &&
              (preview.error ? (
                <LoadError compact error={preview.error} onRetry={preview.reload} />
              ) : !preview.data || preview.data.id !== chosen ? (
                <Placeholder label="Loading this version">
                  <Card className="text-body">
                    <SkeletonLine width="w-full" />
                    <SkeletonLine width="w-full" />
                    <SkeletonLine width="w-1/2" />
                  </Card>
                </Placeholder>
              ) : (
                <Card className="max-h-56 overflow-y-auto text-body whitespace-pre-wrap break-words text-ink">{preview.data.text || 'This version is empty.'}</Card>
              ))}
          </>
        )}
        <DialogActions>
          <Button label="Done" large onClick={onClose} />
          {editable && (
            <Button
              disabled={!chosen || restoring.busy}
              label={restoring.busy ? 'Restoring…' : 'Restore this version'}
              large
              onClick={() =>
                void restoring
                  .run(async () => {
                    await auth.request(`/notes/${noteId}/versions/${chosen}/restore`, { method: 'POST' });
                    return `Restored. The previous version of this ${noun} is still in the history.`;
                  }, 'Could not restore that version')
                  .then((done) => done && onClose())
              }
              primary
            />
          )}
        </DialogActions>
      </div>
    </Dialog>
  );
}
