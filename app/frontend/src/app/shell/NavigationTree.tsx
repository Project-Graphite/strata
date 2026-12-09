import { useEffect, useId, useLayoutEffect, useRef, useState, type CSSProperties, type RefObject } from 'react';
import { useLocation } from 'react-router';
import { Icon, Skeleton, Tip, useLink, useShell } from '../../ui';
import { Reveal } from '../../shared/components/motion';
import { allNodes, keptHref, useNavigation, type NavNode } from '../../shared/navigation/navigation';
import { SpaceMark } from '../../modules/spaces/spaces';
import { CrashBoundary } from '../../shared/components/CrashBoundary';
import { TreeBranch, TreeProvider, useTree } from '../../modules/notes/components/PageTree';
import { SidebarResize } from './SidebarResize';

type Variant = 'sidebar' | 'menu';

const indent = (depth: number) => `${0.75 + depth * 1.75}rem`;

function useCurrent() {
  const { pathname, search } = useLocation();
  return (node: NavNode) => {
    const [path, query] = node.href.split('?');
    return path === pathname && [...new URLSearchParams(query)].every(([key, value]) => new URLSearchParams(search).get(key) === value);
  };
}

function useSectionHref() {
  const { area } = useNavigation();
  const { search } = useLocation();
  return (parent: NavNode, child: NavNode) => (parent === area && child.tab !== false ? keptHref(child.href, parent.keep, search) : child.href);
}

function NodeIcon({ node }: { node: NavNode }) {
  if (node.space) return <SpaceMark space={node.space} />;
  return node.icon ? <Icon name={node.icon} size={18} /> : null;
}

function Badge({ count }: { count?: number }) {
  return count ? <span className="mono-sm text-faint">{count > 99 ? '99+' : count}</span> : null;
}

function NavItem({ depth, node, href = node.href }: { depth: number; node: NavNode; href?: string }) {
  const tree = useTree();
  const Link = useLink();
  const isCurrent = useCurrent();
  const sectionHref = useSectionHref();
  const { area, section } = useNavigation();
  const listId = useId();
  const children = node.children?.filter((child) => child.href !== node.href || child.label !== node.label || child.tree || child.children?.length) ?? [];
  const expandable = children.length > 0 || Boolean(node.tree);
  const open = expandable && tree.open.has(node.id);
  const current = isCurrent(node) && !(open && children.some(isCurrent));
  const holds = node === area || node === section;

  return (
    <li className="nav-item">
      <div className="nav-row" data-holds={(holds && !current) || undefined} style={{ paddingLeft: indent(depth) } as CSSProperties}>
        <Link
          aria-current={current ? 'page' : undefined}
          className="nav-entry"
          href={href}
          onClick={() => {
            if (expandable) tree.toggle(node.id, true);
          }}
        >
          {(node.icon || node.space) && (
            <span className="nav-icon">
              <NodeIcon node={node} />
            </span>
          )}
          <span className="nav-label">{node.label}</span>
          <Badge count={node.badge} />
        </Link>
        {node.add && (
          <Tip title={node.add.label}>
            <button aria-label={node.add.label} className="nav-action" disabled={tree.busy} onClick={() => tree.create(node.add!.spaceId, node.add!.kind)} type="button">
              <Icon name="plus" size={16} />
            </button>
          </Tip>
        )}
        {expandable && (
          <button aria-controls={listId} aria-expanded={open} aria-label={`${open ? 'Collapse' : 'Expand'} ${node.label}`} className="nav-action nav-toggle" onClick={() => tree.toggle(node.id)} type="button">
            <Icon name="chevron-right" size={16} />
          </button>
        )}
      </div>
      {expandable && (
        <Reveal open={open}>
          <ul className="nav-list" id={listId}>
            {children.map((child) => (
              <NavItem depth={depth + 1} href={sectionHref(node, child)} key={child.id} node={child} />
            ))}
            {node.tree && (
              <li className="nav-pages">
                <TreeBranch depth={2 * (depth + 1)} kind={node.tree.kind} parentId={null} spaceId={node.tree.spaceId} writable={node.tree.writable} />
              </li>
            )}
          </ul>
        </Reveal>
      )}
    </li>
  );
}

function RailItem({ node }: { node: NavNode }) {
  const Link = useLink();
  const isCurrent = useCurrent();
  const sectionHref = useSectionHref();
  const { area } = useNavigation();
  const [top, setTop] = useState<number>();
  const item = useRef<HTMLLIElement>(null);
  const flyout = useRef<HTMLDivElement>(null);
  const closing = useRef<number>(undefined);
  const children = node.children?.filter((child) => child.href !== node.href) ?? [];
  const listId = useId();

  const show = () => {
    window.clearTimeout(closing.current);
    if (children.length) setTop(item.current!.getBoundingClientRect().top);
  };
  const hide = () => setTop(undefined);

  useLayoutEffect(() => {
    const panel = flyout.current;
    if (panel && top !== undefined) panel.style.top = `${Math.max(8, Math.min(top, window.innerHeight - panel.offsetHeight - 8))}px`;
  }, [top]);

  useEffect(() => () => window.clearTimeout(closing.current), []);

  const link = (
    <Link
      aria-controls={children.length ? listId : undefined}
      aria-current={isCurrent(node) ? 'page' : undefined}
      aria-expanded={children.length ? top !== undefined : undefined}
      aria-label={node.badge ? `${node.label}, ${node.badge}` : node.label}
      className="nav-entry"
      data-holds={(node === area && !isCurrent(node)) || undefined}
      href={node.href}
    >
      <span className="nav-icon">
        <NodeIcon node={node} />
        {node.badge ? <span aria-hidden="true" className="nav-dot" /> : null}
      </span>
    </Link>
  );

  return (
    <li
      className="nav-item"
      onBlur={(event) => {
        if (!item.current?.contains(event.relatedTarget)) hide();
      }}
      onFocus={show}
      onKeyDown={(event) => {
        if (event.key !== 'Escape' || top === undefined) return;
        event.stopPropagation();
        hide();
        item.current?.querySelector<HTMLElement>('.nav-entry')?.focus();
      }}
      onMouseEnter={show}
      onMouseLeave={() => {
        closing.current = window.setTimeout(hide, 120);
      }}
      ref={item}
    >
      {children.length ? link : <Tip placement="right" title={node.label}>{link}</Tip>}
      {top !== undefined && (
        <div aria-label={node.label} className="nav-flyout" id={listId} ref={flyout} role="group" style={{ top }}>
          <Link className="nav-flyout-title" href={node.href}>
            {node.label}
          </Link>
          <ul className="nav-list">
            {children.map((child) => (
              <li key={child.id}>
                <Link aria-current={isCurrent(child) ? 'page' : undefined} className="nav-entry" href={sectionHref(node, child)} onClick={hide}>
                  <span className="nav-label">{child.label}</span>
                  <Badge count={child.badge} />
                </Link>
              </li>
            ))}
          </ul>
        </div>
      )}
    </li>
  );
}

function useIndicator(nav: RefObject<HTMLElement | null>, enabled: boolean) {
  const [box, setBox] = useState<{ top: number; height: number }>();
  const { pathname, search } = useLocation();
  useLayoutEffect(() => {
    const root = nav.current;
    if (!root || !enabled) return setBox(undefined);
    const measure = () => {
      const row = root.querySelector('[aria-current="page"]')?.closest<HTMLElement>('.nav-row, .page-tree-row');
      const next = row && !row.closest('.reveal:not([data-open])') ? { top: row.getBoundingClientRect().top - root.getBoundingClientRect().top, height: row.offsetHeight } : undefined;
      setBox((shown) => (shown && next && shown.top === next.top && shown.height === next.height ? shown : next));
    };
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(root);
    return () => observer.disconnect();
  }, [enabled, nav, pathname, search]);
  return box;
}

function Tree({ variant }: { variant: Variant }) {
  const { groups, area } = useNavigation();
  const { pathname, search } = useLocation();
  const { collapsed } = useShell();
  const tree = useTree();
  const nav = useRef<HTMLElement>(null);
  const rail = variant === 'sidebar' && collapsed;
  const indicator = useIndicator(nav, variant === 'sidebar' && !rail);
  const opened = area && (area.children?.length || area.tree) ? area.id : undefined;
  const { toggle } = tree;

  useEffect(() => {
    if (opened) toggle(opened, true);
  }, [opened]);

  useEffect(() => {
    if (variant !== 'sidebar') return;
    const timer = window.setTimeout(() => {
      const scroller = nav.current?.parentElement;
      const target = nav.current?.querySelector('[aria-current="page"]') ?? nav.current?.querySelector('[data-holds]');
      if (!scroller || !target) return;
      const view = scroller.getBoundingClientRect();
      const box = target.getBoundingClientRect();
      const by = box.top < view.top ? box.top - view.top : box.bottom > view.bottom ? box.bottom - view.bottom : 0;
      if (by) scroller.scrollBy({ top: by, behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth' });
    }, 350);
    return () => window.clearTimeout(timer);
  }, [area?.id, pathname, search, variant]);

  return (
    <nav aria-label="Navigation" className="nav-tree" data-rail={rail || undefined} data-variant={variant} ref={nav}>
      {indicator && <span aria-hidden="true" className="nav-indicator" style={{ height: indicator.height, translate: `0 ${indicator.top}px` }} />}
      {groups.map((group) => (
        <div className="nav-group" data-group={group.id} key={group.id}>
          {group.label && (
            <p className="nav-group-label" id={`nav-${group.id}`}>
              {group.label}
            </p>
          )}
          <ul aria-labelledby={group.label ? `nav-${group.id}` : undefined} className="nav-list">
            {group.nodes.map((node) => (rail ? <RailItem key={node.id} node={node} /> : <NavItem depth={0} key={node.id} node={node} />))}
          </ul>
        </div>
      ))}
      {variant === 'sidebar' && !rail && <SidebarResize />}
    </nav>
  );
}

function TreeSkeleton() {
  return (
    <div aria-hidden="true" className="nav-tree">
      {[4, 3, 2].map((rows, group) => (
        <div className="nav-group" key={group}>
          {Array.from({ length: rows }, (_, row) => (
            <span className="nav-row nav-skeleton" key={row}>
              <Skeleton className="size-4.5 shrink-0 rounded-mark" />
              <Skeleton className="h-3 w-24" />
            </span>
          ))}
        </div>
      ))}
    </div>
  );
}

export function NavigationTree({ loading = false, variant }: { loading?: boolean; variant: Variant }) {
  const { groups } = useNavigation();
  return (
    <CrashBoundary compact label="Navigation">
      {loading || allNodes(groups).length === 0 ? (
        <TreeSkeleton />
      ) : (
        <TreeProvider>
          <Tree variant={variant} />
        </TreeProvider>
      )}
    </CrashBoundary>
  );
}
