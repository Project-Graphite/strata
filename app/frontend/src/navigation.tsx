import { createContext, useContext, useEffect, useState, useSyncExternalStore } from 'react';
import { useLocation } from 'react-router';
import type { IconName, ShellTab, TabItem } from './ui';
import { appCatalogue, type AppEntry } from './apps';
import { spaceHref, type Space } from './spaces';

export interface NavNode {
  id: string;
  label: string;
  href: string;
  icon?: IconName;
  space?: Space;
  badge?: number;
  within?: string[];
  keep?: string;
  tab?: false;
  children?: NavNode[];
  tree?: { spaceId: string | null; kind: 'note' | 'board'; writable: boolean };
  add?: { label: string; spaceId: string | null; kind: 'note' | 'board' | 'task' };
}

export interface NavGroup {
  id: 'yours' | 'spaces' | 'settings';
  label?: string;
  nodes: NavNode[];
}

const home = { href: '/', label: 'Home', icon: 'home' } as const;

const otherAreas = ['/spaces', '/inbox', '/settings', '/admin', '/save', '/more', '/habits'];

export const phoneTabCount = 2;

const phoneApps = (apps: AppEntry[]) => apps.slice(0, phoneTabCount);

const inside = (pathname: string, href: string) => pathname === href || pathname.startsWith(`${href}/`);

export function areaOf(pathname: string) {
  const space = /^\/spaces\/(?!invitations(?:\/|$))([^/]+)/.exec(pathname);
  if (space) return `/spaces/${space[1]}`;
  if (pathname === '/') return '/';
  const app = appCatalogue.find((candidate) => [candidate.href, ...(candidate.within ?? [])].some((href) => inside(pathname, href)));
  return app?.href ?? otherAreas.find((href) => inside(pathname, href)) ?? null;
}

function spaceNode(space: Space, features: string[]): NavNode {
  const id = `space:${space.id}`;
  const writable = space.role !== 'viewer';
  const sections: (NavNode | false)[] = [
    features.includes('pages') && {
      id: `${id}:pages`,
      label: 'Pages',
      href: spaceHref(space),
      icon: 'file',
      tree: { spaceId: space.id, kind: 'note', writable },
      add: writable ? { label: `Add a page to ${space.name}`, spaceId: space.id, kind: 'note' } : undefined,
    },
    features.includes('boards') && {
      id: `${id}:boards`,
      label: 'Boards',
      href: spaceHref(space, 'boards'),
      icon: 'board',
      tree: { spaceId: space.id, kind: 'board', writable },
      add: writable ? { label: `Add a board to ${space.name}`, spaceId: space.id, kind: 'board' } : undefined,
    },
    features.includes('tasks') && {
      id: `${id}:tasks`,
      label: 'Tasks',
      href: spaceHref(space, 'tasks'),
      icon: 'check-mark',
      add: writable ? { label: `Add a task to ${space.name}`, spaceId: space.id, kind: 'task' } : undefined,
    },
    { id: `${id}:members`, label: 'Members', href: spaceHref(space, 'members'), icon: 'users' },
    { id: `${id}:tags`, label: 'Tags', href: spaceHref(space, 'tags'), icon: 'tag' },
    { id: `${id}:activity`, label: 'Activity', href: spaceHref(space, 'activity'), icon: 'clock' },
    space.role === 'owner' && { id: `${id}:settings`, label: 'Settings', href: spaceHref(space, 'settings'), icon: 'settings' },
  ];
  return { id, label: space.name, href: spaceHref(space), space, children: sections.filter((section) => section !== false) };
}

export const spaceSections = (space: Space, features: string[]) => spaceNode(space, features).children!;

export function navigationTree({
  admin,
  apps,
  budgets,
  dashboards,
  invitations,
  pathname = '',
  spaces,
}: {
  admin: boolean;
  apps: AppEntry[];
  budgets: boolean;
  dashboards: { id: string; name: string }[];
  invitations: number;
  pathname?: string;
  spaces: Space[];
}): NavGroup[] {
  const features = apps.map((app) => app.key);
  return [
    {
      id: 'yours',
      nodes: [
        {
          id: 'home',
          ...home,
          children: dashboards.length > 1 ? dashboards.map((dashboard) => ({ id: `home:${dashboard.id}`, label: dashboard.name, href: `/?d=${dashboard.id}` })) : undefined,
        },
        ...apps.map(
          (app): NavNode => ({
            id: app.key,
            label: app.label,
            href: app.href,
            icon: app.icon,
            within: app.within,
            keep: app.keep,
            children: app.sections
              ?.filter((section) => budgets || !section.budgets || inside(pathname, section.href))
              .map((section) => ({ id: `${app.key}:${section.href}`, label: section.label, href: section.href, tab: section.tab })),
            ...(app.key === 'pages' && {
              tree: { spaceId: null, kind: 'note', writable: true },
              add: { label: 'Add a page', spaceId: null, kind: 'note' },
            }),
          }),
        ),
        { id: 'habits', label: 'Habits', href: '/habits', icon: 'checklist' },
      ],
    },
    {
      id: 'spaces',
      label: 'Spaces',
      nodes: [
        ...spaces.filter((space) => !space.archived || inside(pathname, spaceHref(space))).map((space) => spaceNode(space, features)),
        { id: 'spaces:all', label: 'All spaces', href: '/spaces', icon: 'folder' },
        { id: 'invitations', label: 'Invitations', href: '/spaces/invitations', icon: 'mail', badge: invitations || undefined },
      ],
    },
    {
      id: 'settings',
      nodes: [
        {
          id: 'settings',
          label: 'Settings',
          href: '/settings',
          icon: 'settings',
          children: [
            ['/settings', 'Profile'],
            ['/settings/preferences', 'Preferences'],
            ['/settings/notifications', 'Notifications'],
            ['/settings/apps', 'Apps'],
            ['/settings/tags', 'Your tags'],
            ['/settings/security', 'Security'],
            ['/settings/developer', 'Developer'],
            ['/settings/data', 'Your data'],
            ['/settings/trash', 'Trash'],
            ['/settings/legal', 'Legal'],
          ].map(([href, label]) => ({ id: `settings:${href}`, label, href })),
        },
        ...(admin ? [{ id: 'admin', label: 'Admin', href: '/admin', icon: 'shield' as const }] : []),
      ],
    },
  ];
}

function score(node: NavNode, pathname: string, search: string) {
  const [path, query] = node.href.split('?');
  const wanted = new URLSearchParams(query);
  if (query && [...wanted].some(([key, value]) => new URLSearchParams(search).get(key) !== value)) return -1;
  if (pathname === path) return path.length + (query ? 1 : 0) + 0.5;
  if (path !== '/' && pathname.startsWith(`${path}/`)) return path.length;
  return node.within?.some((href) => inside(pathname, href)) ? 0 : -1;
}

function best(nodes: NavNode[] | undefined, pathname: string, search: string) {
  let found: NavNode | undefined;
  let top = -1;
  for (const node of nodes ?? []) {
    const value = score(node, pathname, search);
    if (value > top) {
      top = value;
      found = node;
    }
  }
  return found;
}

export const allNodes = (groups: NavGroup[]) => groups.flatMap((group) => group.nodes);

export function locate(groups: NavGroup[], pathname: string, search: string, override?: string | null) {
  const nodes = allNodes(groups);
  const area = (override && nodes.find((node) => node.href === override)) || best(nodes, pathname, search);
  return { area, section: area && best(area.children, pathname, search) };
}

export interface Navigation {
  groups: NavGroup[];
  area?: NavNode;
  section?: NavNode;
  sidebar: boolean;
}

export const NavigationContext = createContext<Navigation>({ groups: [], sidebar: false });

export const useNavigation = () => useContext(NavigationContext);

export function keptHref(href: string, keep: string | undefined, search: string) {
  const value = keep && new URLSearchParams(search).get(keep);
  return value ? `${href}?${new URLSearchParams({ [keep]: value })}` : href;
}

export function useSectionTabs(id: string, { current }: { current?: string } = {}): TabItem[] | undefined {
  const { groups, section } = useNavigation();
  const { pathname, search } = useLocation();
  const parent = allNodes(groups).find((candidate) => candidate.id === id);
  const sections = parent?.children ?? groups.find((group) => group.id === id)?.nodes.filter((node) => !node.space);
  const shown = sections?.filter((child) => child.tab !== false);
  return sectionTabs(shown, current ?? (section && sections?.includes(section) ? section.href : best(shown, pathname, search)?.href), (target) => keptHref(target, parent?.keep, search));
}

export const sectionTabs = (sections: NavNode[] | undefined, current: string | undefined, href: (target: string) => string = (target) => target) =>
  sections && sections.length > 1 ? sections.map((section) => ({ active: section.href === current, href: href(section.href), label: section.label })) : undefined;

function onNavigation(changed: () => void) {
  window.navigation?.addEventListener('currententrychange', changed);
  return () => window.navigation?.removeEventListener('currententrychange', changed);
}

export function useSlowNavigation(shown: string) {
  const latest = useSyncExternalStore(onNavigation, () => window.location.pathname);
  const [slow, setSlow] = useState<string>();
  useEffect(() => {
    if (latest === shown) {
      setSlow(undefined);
      return;
    }
    const timer = window.setTimeout(() => setSlow(latest), 300);
    return () => window.clearTimeout(timer);
  }, [latest, shown]);
  return latest !== shown && slow === latest;
}

export const AreaContext = createContext<{ setArea: (area: string | null) => void }>({ setArea: () => {} });

export function useInArea(area: string | null) {
  const { setArea } = useContext(AreaContext);
  useEffect(() => {
    setArea(area);
    return () => setArea(null);
  }, [area, setArea]);
}

export function phoneTabBar(active: string | null, apps: AppEntry[]): ShellTab[] {
  const tab = (href: string, label: string, icon: IconName, current: boolean): ShellTab => ({ active: current, href, icon, label });
  const tabbed = phoneApps(apps);
  return [
    tab(home.href, home.label, home.icon, active === home.href),
    ...tabbed.map((app) => tab(app.href, app.label, app.icon, active === app.href)),
    tab('/spaces', 'Spaces', 'folder', Boolean(active?.startsWith('/spaces'))),
    tab(
      '/more',
      'More',
      'more',
      active !== null && active !== home.href && !active.startsWith('/spaces') && !tabbed.some((app) => app.href === active),
    ),
  ];
}

export function searchEntries(groups: NavGroup[]) {
  return allNodes(groups).flatMap((node) => [
    ...(node.space ? [] : [{ href: node.href, id: node.id, label: node.label, hint: undefined as string | undefined }]),
    ...(node.children ?? [])
      .filter((child) => child.href !== node.href)
      .map((child) => ({ href: child.href, id: child.id, label: child.label, hint: node.label })),
  ]);
}
