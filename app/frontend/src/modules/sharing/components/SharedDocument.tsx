import { useEffect, useMemo, useState } from 'react';
import { LinesSkeleton } from '../../../ui';
import { AwayCheck, LeftSharedPage } from '../../notes/live/AwayCheck';
import { ClosedShareLink } from './ClosedShareLink';
import { FileSourceContext, sharedFiles } from '../../files/file-source';
import { useLiveDocument } from '../../notes/live/live-document';
import { CollaborativeEditor } from '../../notes/editor/NoteEditor';

export default function SharedDocument({ code, editable, noteId, onTitle }: { code: string; editable: boolean; noteId: string; onTitle: (title: string) => void }) {
  const connection = useLiveDocument(noteId, { shareCode: code, onTitle });
  const files = useMemo(() => sharedFiles(code), [code]);
  const [ready, setReady] = useState(false);
  useEffect(() => {
    if (!connection) return;
    const synced = () => setReady(true);
    connection.provider.on('synced', synced);
    if (connection.provider.isSynced) synced();
    return () => {
      connection.provider.off('synced', synced);
    };
  }, [connection]);
  if (connection?.refused === 'closed') return <ClosedShareLink />;
  if (connection?.refused === 'removed' || connection?.refused === 'inactive') return <LeftSharedPage connection={connection} />;
  if (!connection || (!ready && !connection.refused)) return <LinesSkeleton label="Loading the page" lines={6} />;
  return (
    <FileSourceContext.Provider value={files}>
      <CollaborativeEditor connection={connection} editable={editable} noteId={noteId} quick={false} spaceId="" />
      <AwayCheck connection={connection} />
    </FileSourceContext.Provider>
  );
}
