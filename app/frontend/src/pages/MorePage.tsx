import { Page } from '../components/Page';
import { NavigationTree } from '../components/NavigationTree';

export function MorePage() {
  return (
    <Page title="More" titleHidden>
      <NavigationTree variant="menu" />
    </Page>
  );
}
