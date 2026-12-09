import { AddButton } from '../../../ui';
import { usePagePrimary } from '../../../shared/components/Page';
import { BoardGrid, useCreateBoard } from '../../boards/pages/BoardsIndex';

export function SpaceBoards() {
  const creating = useCreateBoard();
  usePagePrimary(creating.create && <AddButton disabled={creating.busy} label="New board" large onClick={creating.create} primary />);
  return <BoardGrid />;
}
