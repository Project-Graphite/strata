import { Fragment, useContext } from 'react';
import { Icon, Menu, Skeleton, Tip, useLink } from '../../ui';
import { useLocation, useNavigate } from 'react-router';
import { collapseCrumbs } from './breadcrumbs';
import { HeaderTitleContext } from '../../shared/navigation/header-title';
import { allNodes, useNavigation } from '../../shared/navigation/navigation';
import { noteAddress, noteHref, noteTitle, pageHref } from '../../modules/notes/notes';
import { usePageNavigation } from '../../modules/notes/page-navigation';
import { findSpace, spaceHref, useAllSpaces, useCurrentSpace } from '../../modules/spaces/spaces';

const areaNames: Record<string, string> = { '/inbox': 'Inbox', '/save': 'Save', '/more': 'More' };

export function SpaceNavigation({ active }: { active: string | null }) {
  const spaces = useAllSpaces();
  const { space } = useCurrentSpace();
  const { groups, area, section } = useNavigation();
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const CrumbLink = useLink();
  const heading = useContext(HeaderTitleContext)?.title;
  const [currentPage] = usePageNavigation();
  const page = currentPage && pathname === noteHref(currentPage) ? currentPage : undefined;
  const home = space ?? findSpace(spaces.data, page?.spaceId ?? undefined);
  const spaceNode = home && allNodes(groups).find((node) => node.id === `space:${home.id}`);
  const rootNode = spaceNode ?? area;
  const root = home ? { href: spaceHref(home), label: home.name } : rootNode ? { href: rootNode.href, label: rootNode.label } : { href: active ?? '/', label: areaNames[active ?? '/'] ?? 'Home' };
  const sectionNode = page && spaceNode ? spaceNode.children?.find((node) => node.id === `${spaceNode.id}:${page.kind === 'board' ? 'boards' : 'pages'}`) : rootNode === area ? section : undefined;
  const sectionCrumb = sectionNode && sectionNode.href !== root.href ? [{ href: sectionNode.href, label: sectionNode.label }] : [];
  const current = heading?.pathname === pathname ? heading : undefined;
  const parents = page?.path.map((parent) => ({ href: pageHref(noteAddress(parent)), label: parent.title || 'Untitled' })) ?? (current?.back && current.back.to !== root.href && current.back.to !== sectionNode?.href ? [{ href: current.back.to, label: current.back.label }] : []);
  const title = page ? noteTitle(page) : /^\/(?:pages|boards)\/(?!quick-notes$|drafts$)[^/]+$/.test(pathname) ? undefined : current?.title !== root.label && current?.title !== sectionNode?.label ? current?.title : undefined;
  const { shown, hidden } = collapseCrumbs([root, ...sectionCrumb, ...parents, ...(title ? [{ label: title }] : []), ...(current?.subpage ? [{ label: current.subpage }] : [])]);
  const currentCrumb = shown.at(-1)!;
  if (spaces.loading) return <nav aria-label="Breadcrumb" className="space-navigation"><Skeleton className="h-8 w-36 max-w-full rounded-field" /></nav>;
  return (
    <nav aria-label="Breadcrumb" className="space-navigation min-w-0 flex-1 text-small text-muted">
      <ol className="m-0 flex min-w-0 list-none items-center gap-2 p-0">
        {shown.map((crumb, index) => (
          <Fragment key={`${index}-${crumb.label}`}>
            {index === 1 && hidden.length > 0 && <li className="hidden shrink-0 items-center gap-2 md:flex">
              <span aria-hidden="true" className="shrink-0"><Icon name="chevron-right" size={16} /></span>
              <Menu items={hidden.map((parent) => ({ label: parent.label, onSelect: () => navigate(parent.href!) }))} label="Breadcrumb navigation" trigger="…" triggerLabel="Show parent pages" triggerClassName="min-h-11 min-w-8 px-1" />
            </li>}
            <li className={crumb === currentCrumb ? 'flex min-w-0 items-center gap-2' : 'hidden min-w-0 max-w-40 shrink-[2] items-center gap-2 md:flex'}>
              {index > 0 && <span aria-hidden="true" className="hidden shrink-0 md:inline-flex"><Icon name="chevron-right" size={16} /></span>}
              {crumb === currentCrumb ? (
                <Tip title={crumb.label}><span aria-current="page" className="truncate text-ink">{crumb.label}</span></Tip>
              ) : crumb.href ? (
                <Tip title={crumb.label}><CrumbLink className="truncate text-muted no-underline hover:underline" href={crumb.href}>{crumb.label}</CrumbLink></Tip>
              ) : (
                <Tip title={crumb.label}><span className="truncate">{crumb.label}</span></Tip>
              )}
            </li>
          </Fragment>
        ))}
      </ol>
    </nav>
  );
}
