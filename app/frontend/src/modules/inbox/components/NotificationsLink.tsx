import { Icon, ListRow } from '../../../ui';
import { Section } from '../../../shared/components/Page';

export function NotificationsLink({ children }: { children: string }) {
  return (
    <Section title="Notifications">
      <ul className="panel-rows">
        <ListRow href="/settings/notifications" lead={<Icon name="bell" size={18} />} meta={children} title="Choose where these reach you" />
      </ul>
    </Section>
  );
}