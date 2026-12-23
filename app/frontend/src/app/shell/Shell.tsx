import { Fragment, lazy, Suspense, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router';
import { AppShell, ButtonLink, ErrorState, IconButton, IconLink, PageSkeleton, PageTransition, Skeleton, SnackbarProvider, useCommandShortcut, useMediaQuery } from '../../ui';
import { onOutage } from '../../shared/api/api';
import { apiUrl } from '../../shared/lib/native-capture';
import { watchChanges } from '../../shared/api/changes';
import { hadSession, isAdmin, useAuth } from '../../shared/session/auth';
import { useSignUp } from '../../shared/session/sign-up';
import { InboxContext } from '../../modules/inbox/inbox';
import { enabledApps } from '../../shared/navigation/apps';
import { AreaContext, areaOf, locate, NavigationContext, navigationTree, phoneTabBar, useNavigation, useSlowNavigation } from '../../shared/navigation/navigation';
import { ActiveSpaceProvider, SpacesContext, type Space } from '../../modules/spaces/spaces';
import { PageNavigationProvider } from '../../modules/notes/page-navigation';
import { pageScroller } from '../../shared/lib/page-scroll';
import { useAction } from '../../shared/api/useAction';
import { useResource, type Resource } from '../../shared/api/useResource';
import { AboutLinks } from './AboutLinks';
import { AccountMenu } from './AccountMenu';
import { CrashBoundary } from '../../shared/components/CrashBoundary';
import { OutageGate } from '../outage/OutageGate';
import { NavigationTree } from './NavigationTree';
import { UpdatePrompt } from './UpdatePrompt';
import { StrataMark } from './StrataMark';
import { SiteBackdrop } from '../../modules/dashboard/backdrop';
import { SpaceNavigation } from './SpaceNavigation';
import { HeaderTitleProvider } from '../../shared/navigation/header-title';

const SearchPalette = lazy(() => import('./SearchPalette').then((module) => ({ default: module.SearchPalette })));

function SiteFooter() {
  return (
    <footer className="shell mt-16 border-t border-line-soft py-8">
      <AboutLinks />
    </footer>
  );
}

function ScrollToTop() {
  const { pathname } = useLocation();
  const { area, section } = useNavigation();
  const view = (section?.href.split('?')[0] === pathname && area?.id) || pathname;
  useLayoutEffect(() => {
    pageScroller().scrollTo({ top: 0, behavior: 'instant' });
  }, [view]);
  return null;
}

function RouteAnnouncer() {
  const { pathname } = useLocation();
  const landed = useRef(pathname);
  const [heard, setHeard] = useState('');
  useEffect(() => {
    if (pathname === landed.current) return;
    landed.current = '';
    const timer = window.setTimeout(() => setHeard(document.title.replace(/ · Strata$/, '')), 600);
    return () => window.clearTimeout(timer);
  }, [pathname]);
  return (
    <p aria-live="polite" className="sr-only">
      {heard}
    </p>
  );
}

const routeLayout = (pathname: string) => /^\/(?:spaces\/(?!invitations(?:\/|$))[^/]+|settings)(?=\/|$)/.exec(pathname)?.[0] ?? pathname;

function ShellFrame({ inbox, spaces }: { inbox: Resource<{ unread: number }>; spaces: Resource<Space[]> }) {
  const auth = useAuth();
  const signUp = useSignUp();
  const navigate = useNavigate();
  const { pathname, search } = useLocation();
  const signingOut = useAction();
  const pageRoute = /^\/(?:(?:pages|boards|share)\/[^/]+|pages)\/?$/.test(pathname);
  const subscribeToOutage = useCallback((listener: () => void) => pageRoute ? () => {} : onOutage(listener), [pageRoute]);
  const unread = inbox.data?.unread ?? 0;
  const [searching, setSearching] = useState(false);
  const [expectSession] = useState(hadSession);
  const [areaOverride, setArea] = useState<string | null>(null);
  const areaContext = useMemo(() => ({ setArea }), []);
  const signedIn = Boolean(auth.user);
  const transitions = useMediaQuery('(min-width: 64rem) and (pointer: fine) and (prefers-reduced-motion: no-preference)');
  const apps = useMemo(() => enabledApps(auth.user), [auth.user]);
  const me = useResource<{ budgetsEnabled: boolean }>('/me', true, { live: ['spending'] });
  const dashboards = useResource<{ id: string; name: string }[]>('/me/dashboards', true, { live: ['dashboards'] });
  const invitations = useResource<unknown[]>('/me/invitations', true, { live: ['spaces', 'inbox'] });
  const groups = useMemo(
    () =>
      navigationTree({
        admin: isAdmin(auth.user),
        apps,
        budgets: me.data?.budgetsEnabled !== false,
        dashboards: dashboards.data ?? [],
        invitations: invitations.data?.length ?? 0,
        pathname,
        spaces: spaces.data ?? [],
      }),
    [apps, auth.user, dashboards.data, invitations.data, me.data, pathname, spaces.data],
  );
  const showSidebar = auth.user || (!auth.ready && expectSession);
  const navigation = useMemo(() => ({ groups, sidebar: Boolean(showSidebar), ...locate(groups, pathname, search, areaOverride) }), [areaOverride, groups, pathname, search, showSidebar]);
  const active = areaOverride ?? navigation.area?.href ?? areaOf(pathname);
  const openSearch = useCallback(() => signedIn && setSearching(true), [signedIn]);
  useCommandShortcut(openSearch);

  useEffect(() => (signedIn ? watchChanges(auth.request) : undefined), [auth.request, signedIn]);

  const slowNavigation = useSlowNavigation(pathname);
  const layout = routeLayout(pathname);
  const content = useMemo(
    () => (
      <CrashBoundary resetKey={pathname}>
        <Suspense fallback={<PageSkeleton label="Loading page" />}>
          {transitions ? <PageTransition page={areaOf(layout) ?? layout}><Fragment key={layout}><Outlet /></Fragment></PageTransition> : <Fragment key={layout}><Outlet /></Fragment>}
        </Suspense>
      </CrashBoundary>
    ),
    [layout, pathname, transitions],
  );

  return (
    <NavigationContext.Provider value={navigation}>
      <ScrollToTop />
      <RouteAnnouncer />
      <AppShell
        actions={
          !auth.ready ? (
            <Skeleton className="h-9 w-9 rounded-full" />
          ) : auth.user ? (
            <>
              <SpaceNavigation active={active} />
              <div className="shell-account-actions ml-auto flex shrink-0 items-center gap-2">
                <IconButton icon="search" label="Search (Ctrl+K)" onClick={openSearch} />
                <IconLink badge={unread} icon="bell" label={unread ? `Inbox, ${unread} unread` : 'Inbox'} to="/inbox" />
                <AccountMenu
                  onSignOut={() =>
                    void signingOut.run(async () => {
                      await auth.logout();
                      navigate('/');
                      return '';
                    }, 'Could not sign out')
                  }
                />
              </div>
            </>
          ) : (
            <>
              <ButtonLink label="Sign in" to="/login" />
              {signUp.data?.mode !== 'closed' && (
                <span className="hidden sm:inline-flex">
                  <ButtonLink label="Create account" primary to="/register" />
                </span>
              )}
            </>
          )
        }
        brand={{ href: '/', mark: <StrataMark />, name: 'Strata' }}
        footer={auth.ready && !signedIn && <SiteFooter />}
        nav={[]}
        sidebar={
          showSidebar && (
            <NavigationTree loading={!auth.user || spaces.loading} variant="sidebar" />
          )
        }
        tabs={
          auth.user
            ? phoneTabBar(active, apps)
            : [
                { href: '/', label: 'Home', icon: 'home', active: pathname === '/' },
                { href: '/login', label: 'Sign in', icon: 'user', active: pathname === '/login', loading: !auth.ready },
              ]
        }
      >
        <OutageGate healthUrl={apiUrl('/health')} key={pageRoute ? 'page' : 'app'} subscribe={subscribeToOutage}>
          {auth.restoreError ? (
            <ErrorState onRetry={() => window.location.reload()} title="Your session could not be restored">
              {auth.restoreError}
            </ErrorState>
          ) : (
            <AreaContext.Provider value={areaContext}>
              {slowNavigation ? <PageSkeleton label="Loading page" /> : content}
            </AreaContext.Provider>
          )}
        </OutageGate>
      </AppShell>
      {searching && (
        <Suspense fallback={null}>
          <CrashBoundary compact label="Search">
            <SearchPalette onClose={() => setSearching(false)} />
          </CrashBoundary>
        </Suspense>
      )}
      <UpdatePrompt />
    </NavigationContext.Provider>
  );
}

export function Shell() {
  const auth = useAuth();
  const spaces = useResource<Space[]>('/spaces', true);
  const inbox = useResource<{ unread: number }>('/me/inbox/summary', true, { live: ['inbox'] });

  return (
    <SpacesContext.Provider value={spaces}>
      <InboxContext.Provider value={inbox}>
        <SnackbarProvider>
          <ActiveSpaceProvider key={auth.user?.id}><SiteBackdrop>
            <HeaderTitleProvider enabled={Boolean(auth.user)}><PageNavigationProvider key={auth.user?.id}><ShellFrame inbox={inbox} spaces={spaces} /></PageNavigationProvider></HeaderTitleProvider>
          </SiteBackdrop></ActiveSpaceProvider>
        </SnackbarProvider>
      </InboxContext.Provider>
    </SpacesContext.Provider>
  );
}
