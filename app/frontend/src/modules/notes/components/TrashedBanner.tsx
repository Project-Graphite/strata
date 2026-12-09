import { Banner, IconButton } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { announcePagesChanged, noteTitle, pageNoun, type NoteDetails } from '../notes';
import { useAction } from '../../../shared/api/useAction';

export function TrashedBanner({ details, onRestored }: { details: NoteDetails; onRestored: () => void }) {
  const auth = useAuth();
  const { run } = useAction();
  const restorable = details.permissions.organize || details.spaceId === null;
  return (
    <Banner
      action={restorable && <IconButton icon="undo" label="Restore from the trash" onClick={() => void run(async () => {
        await auth.request(`/items/${details.id}/restore`, { method: 'POST' });
        announcePagesChanged();
        onRestored();
        return `Restored ${noteTitle(details)}.`;
      }, `Could not restore the ${pageNoun(details)}`)} />}
      title={`This ${pageNoun(details)} is in the trash`}
      tone="warning"
    >
      {restorable ? 'Restore it to edit it again.' : 'Someone who can edit it can restore it from the trash.'}
    </Banner>
  );
}
