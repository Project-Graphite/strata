import { Page } from '../../shared/components/Page';
import { NavigationTree } from './NavigationTree';

export function MorePage() {
  return (
    <Page title="More" titleHidden>
      <NavigationTree variant="menu" />
    </Page>
  );
}
