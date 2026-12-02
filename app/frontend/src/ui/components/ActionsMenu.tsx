import { Icon } from './Icon';
import { NestedMenu, type MenuItems } from './NestedMenu';

export function ActionsMenu({ items, name }: { items: MenuItems; name: string }) {
  return <NestedMenu items={items} label={`${name} actions`} trigger={<Icon name="more" size={18} />} triggerLabel={`Actions for ${name}`} />;
}
