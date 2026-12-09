import { lazy, useEffect, useEffectEvent, useRef } from 'react';
import { Link, Navigate, Outlet, Route, Routes, useLocation, useNavigate, useParams, type Location } from 'react-router';
import { FormPanelSkeleton, PageSkeleton, UiProvider, type UiLinkProps } from '../ui';
import { enabledApps } from '../shared/navigation/apps';
import { useAuth } from '../shared/session/auth';
import { Shell } from './shell/Shell';
import { HomePage } from '../modules/dashboard/pages/HomePage';
import { phoneTabBar } from '../shared/navigation/navigation';
import { LoginPage } from '../modules/auth/pages/LoginPage';
import { isNativeAndroid, moveCaptureEndpoint, StrataCapture } from '../shared/lib/native-capture';
import { prefetchRoute, usePrefetchRoutes } from './route-data';

const AdminPage = lazy(() => import('../modules/admin/pages/AdminPage').then((module) => ({ default: module.AdminPage })));
const AgendaPage = lazy(() => import('../modules/agenda/pages/AgendaPage').then((module) => ({ default: module.AgendaPage })));
const BoardPage = lazy(() => import('../modules/boards/pages/BoardPage').then((module) => ({ default: module.BoardPage })));
const BoardsIndex = lazy(() => import('../modules/boards/pages/BoardsIndex').then((module) => ({ default: module.BoardsIndex })));
const BookmarkPage = lazy(() => import('../modules/bookmarks/pages/BookmarkPage').then((module) => ({ default: module.BookmarkPage })));
const BookmarksPage = lazy(() => import('../modules/bookmarks/pages/BookmarksPage').then((module) => ({ default: module.BookmarksPage })));
const CalendarsPage = lazy(() => import('../modules/agenda/pages/CalendarsPage').then((module) => ({ default: module.CalendarsPage })));
const EventPage = lazy(() => import('../modules/agenda/pages/EventPage').then((module) => ({ default: module.EventPage })));
const FilesPage = lazy(() => import('../modules/files/pages/FilesPage').then((module) => ({ default: module.FilesPage })));
const DrivePage = lazy(() => import('../modules/files/pages/DrivePage').then((module) => ({ default: module.DrivePage })));
const GoalPage = lazy(() => import('../modules/goals/pages/GoalPage').then((module) => ({ default: module.GoalPage })));
const GoalsPage = lazy(() => import('../modules/goals/pages/GoalsPage').then((module) => ({ default: module.GoalsPage })));
const InboxPage = lazy(() => import('../modules/inbox/pages/InboxPage').then((module) => ({ default: module.InboxPage })));
const InvitationsPage = lazy(() => import('../modules/spaces/pages/InvitationsPage').then((module) => ({ default: module.InvitationsPage })));
const InvitePage = lazy(() => import('../modules/spaces/pages/InvitePage').then((module) => ({ default: module.InvitePage })));
const JournalPage = lazy(() => import('../modules/journal/pages/JournalPage').then((module) => ({ default: module.JournalPage })));
const PagesIndex = lazy(() => import('../modules/notes/pages/PagesIndex').then((module) => ({ default: module.PagesIndex })));
const PeoplePage = lazy(() => import('../modules/people/pages/PeoplePage').then((module) => ({ default: module.PeoplePage })));
const PersonPage = lazy(() => import('../modules/people/pages/PersonPage').then((module) => ({ default: module.PersonPage })));
const MealPlanPage = lazy(() => import('../modules/recipes/pages/MealPlanPage').then((module) => ({ default: module.MealPlanPage })));
const RecipePage = lazy(() => import('../modules/recipes/pages/RecipePage').then((module) => ({ default: module.RecipePage })));
const RecipesPage = lazy(() => import('../modules/recipes/pages/RecipesPage').then((module) => ({ default: module.RecipesPage })));
const NotFoundPage = lazy(() => import('../shared/components/NotFoundPage').then((module) => ({ default: module.NotFoundPage })));
const NetWorthPage = lazy(() => import('../modules/spending/pages/NetWorthPage').then((module) => ({ default: module.NetWorthPage })));
const SpendingAccountsPage = lazy(() => import('../modules/spending/pages/SpendingAccountsPage').then((module) => ({ default: module.SpendingAccountsPage })));
const SpendingInsightsPage = lazy(() => import('../modules/spending/pages/SpendingInsightsPage').then((module) => ({ default: module.SpendingInsightsPage })));
const SpendingPage = lazy(() => import('../modules/spending/pages/SpendingPage').then((module) => ({ default: module.SpendingPage })));
const TransactionsPage = lazy(() => import('../modules/spending/pages/TransactionsPage').then((module) => ({ default: module.TransactionsPage })));
const PrivacyPage = lazy(() => import('../modules/legal/pages/LegalPages').then((module) => ({ default: module.PrivacyPage })));
const RecurringPage = lazy(() => import('../modules/spending/pages/RecurringPage').then((module) => ({ default: module.RecurringPage })));
const MorePage = lazy(() => import('./shell/MorePage').then((module) => ({ default: module.MorePage })));
const NotePage = lazy(() => import('../modules/notes/pages/NotePage').then((module) => ({ default: module.NotePage })));
const ForgotPasswordPage = lazy(() => import('../modules/auth/pages/PasswordPages').then((module) => ({ default: module.ForgotPasswordPage })));
const ResetPasswordPage = lazy(() => import('../modules/auth/pages/PasswordPages').then((module) => ({ default: module.ResetPasswordPage })));
const RegisterPage = lazy(() => import('../modules/auth/pages/RegisterPage').then((module) => ({ default: module.RegisterPage })));
const GoogleCallbackPage = lazy(() => import('../modules/auth/pages/GoogleCallbackPage').then((module) => ({ default: module.GoogleCallbackPage })));
const RsvpPage = lazy(() => import('../modules/sharing/pages/RsvpPages').then((module) => ({ default: module.RsvpPage })));
const SharePage = lazy(() => import('../modules/sharing/pages/RsvpPages').then((module) => ({ default: module.SharePage })));
const SavePage = lazy(() => import('../modules/bookmarks/pages/SavePage').then((module) => ({ default: module.SavePage })));
const DataSettings = lazy(() => import('../modules/settings/pages/DataSettings').then((module) => ({ default: module.DataSettings })));
const LegalSettings = lazy(() => import('../modules/settings/pages/LegalSettings').then((module) => ({ default: module.LegalSettings })));
const DeveloperSettings = lazy(() => import('../modules/settings/pages/DeveloperSettings').then((module) => ({ default: module.DeveloperSettings })));
const AppsSettings = lazy(() => import('../modules/settings/pages/AppsSettings').then((module) => ({ default: module.AppsSettings })));
const PreferencesSettings = lazy(() => import('../modules/settings/pages/PreferencesSettings').then((module) => ({ default: module.PreferencesSettings })));
const NotificationSettings = lazy(() => import('../modules/settings/pages/NotificationSettings').then((module) => ({ default: module.NotificationSettings })));
const ProfileSettings = lazy(() => import('../modules/settings/pages/ProfileSettings').then((module) => ({ default: module.ProfileSettings })));
const SecuritySettings = lazy(() => import('../modules/settings/pages/SecuritySettings').then((module) => ({ default: module.SecuritySettings })));
const SettingsLayout = lazy(() => import('../modules/settings/pages/SettingsLayout').then((module) => ({ default: module.SettingsLayout })));
const TrashSettings = lazy(() => import('../modules/settings/pages/TrashSettings').then((module) => ({ default: module.TrashSettings })));
const TagsSettings = lazy(() => import('../modules/settings/pages/TagsSettings').then((module) => ({ default: module.TagsSettings })));
const SpaceActivity = lazy(() => import('../modules/spaces/pages/SpaceActivity').then((module) => ({ default: module.SpaceActivity })));
const SpaceItems = lazy(() => import('../modules/spaces/pages/SpaceItems').then((module) => ({ default: module.SpaceItems })));
const SpaceLayout = lazy(() => import('../modules/spaces/pages/SpaceLayout').then((module) => ({ default: module.SpaceLayout })));
const SpaceMembers = lazy(() => import('../modules/spaces/pages/SpaceMembers').then((module) => ({ default: module.SpaceMembers })));
const HabitsPage = lazy(() => import('../modules/habits/pages/HabitsPage').then((module) => ({ default: module.HabitsPage })));
const SpaceBoards = lazy(() => import('../modules/spaces/pages/SpaceBoards').then((module) => ({ default: module.SpaceBoards })));
const SpaceSettings = lazy(() => import('../modules/spaces/pages/SpaceSettings').then((module) => ({ default: module.SpaceSettings })));
const SpaceNotes = lazy(() => import('../modules/spaces/pages/SpaceNotes').then((module) => ({ default: module.SpaceNotes })));
const SpacesPage = lazy(() => import('../modules/spaces/pages/SpacesPage').then((module) => ({ default: module.SpacesPage })));
const SpaceTags = lazy(() => import('../modules/spaces/pages/SpaceTags').then((module) => ({ default: module.SpaceTags })));
const SpaceTasks = lazy(() => import('../modules/spaces/pages/SpaceTasks').then((module) => ({ default: module.SpaceTasks })));
const TasksPage = lazy(() => import('../modules/tasks/pages/TasksPage').then((module) => ({ default: module.TasksPage })));
const TermsPage = lazy(() => import('../modules/legal/pages/LegalPages').then((module) => ({ default: module.TermsPage })));
const TidyPage = lazy(() => import('../modules/tidy/pages/TidyPage').then((module) => ({ default: module.TidyPage })));
const VerifyPage = lazy(() => import('../modules/auth/pages/VerifyPage').then((module) => ({ default: module.VerifyPage })));
const WallPage = lazy(() => import('../modules/dashboard/pages/Dashboard').then((module) => ({ default: module.WallPage })));

function Protected() {
  const auth = useAuth();
  const location = useLocation();
  if (!auth.ready) {
    return <PageSkeleton label="Loading your session" />;
  }
  return auth.user ? <Outlet /> : <Navigate replace state={{ from: location }} to="/login" />;
}

function AppRoute({ app }: { app: string }) {
  const auth = useAuth();
  const location = useLocation();
  return auth.user?.features.includes(app) ? <Outlet /> : <Navigate replace state={{ app, from: location }} to="/settings/apps" />;
}

function SignedOutLogin() {
  const auth = useAuth();
  const location = useLocation();
  if (!auth.ready) {
    return <FormPanelSkeleton label="Loading your session" />;
  }
  const from = (location.state as { from?: Location } | null)?.from;
  return auth.user ? <Navigate replace to={from ?? '/'} /> : <LoginPage />;
}

function Moved({ to }: { to: string }) {
  const { search } = useLocation();
  return <Navigate replace to={`${to}${search}`} />;
}

function MovedPage() {
  const { id } = useParams();
  const { search, hash } = useLocation();
  return <Navigate replace to={`/pages/${id}${search}${hash}`} />;
}

const legacyRoutes = [
  ['todo', '/tasks'],
  ['today', '/agenda/day'],
  ['storage', '/files'],
  ['recurring', '/spending/recurring'],
  ['review', '/journal'],
  ['invitations', '/spaces/invitations'],
  ['menu', '/more'],
  ['trash', '/settings/trash'],
] as const;

function RouterLink({ href, onFocus, onMouseEnter, onMouseLeave, onPointerDown, ...props }: UiLinkProps) {
  const { request, user } = useAuth();
  const intent = useRef<number>(undefined);
  const prefetch = () => prefetchRoute(href, user && { id: user.id, request });
  return (
    <Link
      onFocus={(event) => {
        prefetch();
        onFocus?.(event);
      }}
      onMouseEnter={(event) => {
        prefetchRoute(href);
        intent.current = window.setTimeout(prefetch, 80);
        onMouseEnter?.(event);
      }}
      onMouseLeave={(event) => {
        window.clearTimeout(intent.current);
        onMouseLeave?.(event);
      }}
      onPointerDown={(event) => {
        prefetch();
        onPointerDown?.(event);
      }}
      to={href}
      {...props}
    />
  );
}

export function App() {
  const { user } = useAuth();
  usePrefetchRoutes(user && phoneTabBar(null, enabledApps(user)).map((tab) => tab.href));
  const navigate = useNavigate();
  const openShare = useEffectEvent(() => navigate('/save'));
  useEffect(() => {
    if (!isNativeAndroid()) return;
    void moveCaptureEndpoint();
    const listening = StrataCapture.addListener('share', () => openShare());
    return () => void listening.then((handle) => handle.remove());
  }, []);
  return (
    <UiProvider link={RouterLink}>
      <Routes>
        <Route element={<Shell />}>
          <Route index element={<HomePage />} />
          <Route path="privacy" element={<PrivacyPage />} />
          <Route path="terms" element={<TermsPage />} />
          <Route path="register" element={<RegisterPage />} />
          <Route path="verify" element={<VerifyPage />} />
          <Route path="login" element={<SignedOutLogin />} />
          <Route path="google/callback" element={<GoogleCallbackPage />} />
          <Route path="forgot-password" element={<ForgotPasswordPage />} />
          <Route path="reset-password" element={<ResetPasswordPage />} />
          <Route path="invite/:code" element={<InvitePage />} />
          <Route path="rsvp/:code" element={<RsvpPage />} />
          <Route path="share/:code" element={<SharePage />} />
          <Route path="s/:code" element={<SharePage />} />
          {legacyRoutes.map(([path, to]) => (
            <Route element={<Moved to={to} />} key={path} path={path} />
          ))}
          <Route element={<Protected />}>
            <Route path="wall" element={<WallPage />} />
            <Route element={<AppRoute app="tasks" />}>
              <Route path="tasks" element={<TasksPage />} />
            </Route>
            <Route element={<AppRoute app="agenda" />}>
              <Route path="agenda">
                <Route index element={<AgendaPage key="start" />} />
                <Route path="today" element={<Moved to="/agenda/day" />} />
                <Route path="list" element={<AgendaPage key="list" view="list" />} />
                <Route path="day" element={<AgendaPage key="day" view="day" />} />
                <Route path="week" element={<AgendaPage key="week" view="week" />} />
                <Route path="month" element={<AgendaPage key="month" view="month" />} />
                <Route path="calendars" element={<CalendarsPage />} />
              </Route>
            </Route>
            <Route path="events/:id" element={<EventPage />} />
            <Route element={<AppRoute app="pages" />}>
              <Route path="pages">
                <Route index element={<PagesIndex key="pages" section="pages" />} />
                <Route path="quick-notes" element={<PagesIndex key="quick-notes" section="quick-notes" />} />
                <Route path="drafts" element={<PagesIndex key="drafts" section="drafts" />} />
              </Route>
            </Route>
            <Route element={<AppRoute app="boards" />}>
              <Route path="boards" element={<BoardsIndex key="boards" section="boards" />} />
              <Route path="boards/drafts" element={<BoardsIndex key="drafts" section="drafts" />} />
            </Route>
            <Route path="pages/:id" element={<NotePage />} />
            <Route path="notes/:id" element={<MovedPage />} />
            <Route path="boards/:id" element={<BoardPage />} />
            <Route element={<AppRoute app="bookmarks" />}>
              <Route path="bookmarks" element={<BookmarksPage />} />
              <Route path="bookmarks/:id" element={<BookmarkPage />} />
            </Route>
            <Route element={<AppRoute app="journal" />}>
              <Route path="journal" element={<JournalPage />} />
              <Route path="journal/:id" element={<NotePage />} />
            </Route>
            <Route element={<AppRoute app="files" />}>
              <Route path="files" element={<DrivePage />} />
              <Route path="files/spaces" element={<Moved to="/files" />} />
              <Route path="files/storage" element={<FilesPage />} />
            </Route>
            <Route element={<AppRoute app="spending" />}>
              <Route path="spending">
                <Route index element={<SpendingPage key="overview" tab="overview" />} />
                <Route path="transactions" element={<TransactionsPage />} />
                <Route path="accounts" element={<SpendingAccountsPage />} />
                <Route path="budgets" element={<SpendingPage key="budgets" tab="budgets" />} />
                <Route path="recurring" element={<RecurringPage />} />
                <Route path="insights" element={<SpendingInsightsPage />} />
                <Route path="net-worth" element={<NetWorthPage />} />
              </Route>
            </Route>
            <Route path="spaces">
              <Route index element={<SpacesPage />} />
              <Route path="invitations" element={<InvitationsPage />} />
              <Route path=":id" element={<SpaceLayout />}>
                <Route index element={<SpaceNotes />} />
                <Route path="pages" element={<Navigate replace to=".." />} />
                <Route path="boards" element={<SpaceBoards />} />
                <Route path="items" element={<SpaceItems />} />
                <Route path="tasks" element={<SpaceTasks />} />
                <Route path="settings" element={<SpaceSettings />} />
                <Route path="tags" element={<SpaceTags />} />
                <Route path="members" element={<SpaceMembers />} />
                <Route path="activity" element={<SpaceActivity />} />
              </Route>
            </Route>
            <Route path="habits" element={<HabitsPage />} />
            <Route element={<AppRoute app="goals" />}>
              <Route path="goals" element={<GoalsPage />} />
              <Route path="goals/:id" element={<GoalPage />} />
            </Route>
            <Route element={<AppRoute app="people" />}>
              <Route path="people" element={<PeoplePage />} />
              <Route path="people/:id" element={<PersonPage />} />
            </Route>
            <Route element={<AppRoute app="recipes" />}>
              <Route path="recipes" element={<RecipesPage />} />
              <Route path="recipes/plan" element={<MealPlanPage />} />
              <Route path="recipes/:id" element={<RecipePage />} />
            </Route>
            <Route element={<AppRoute app="tidy" />}>
              <Route path="tidy" element={<TidyPage key="suggestions" section="suggestions" />} />
              <Route path="tidy/yours" element={<TidyPage key="yours" section="yours" />} />
              <Route path="tidy/folder" element={<TidyPage key="folder" section="folder" />} />
              <Route path="tidy/history" element={<TidyPage key="history" section="history" />} />
            </Route>
            <Route path="inbox" element={<InboxPage />} />
            <Route path="more" element={<MorePage />} />
            <Route path="save" element={<SavePage />} />
            <Route path="admin" element={<AdminPage />} />
            <Route path="settings" element={<SettingsLayout />}>
              <Route index element={<ProfileSettings />} />
          <Route path="preferences" element={<PreferencesSettings />} />
          <Route path="notifications" element={<NotificationSettings />} />
              <Route path="apps" element={<AppsSettings />} />
              <Route path="tags" element={<TagsSettings />} />
              <Route path="security" element={<SecuritySettings />} />
              <Route path="developer" element={<DeveloperSettings />} />
              <Route path="data" element={<DataSettings />} />
              <Route path="trash" element={<TrashSettings />} />
              <Route path="legal">
                <Route index element={<LegalSettings />} />
                <Route path="terms" element={<LegalSettings page="terms" />} />
                <Route path="privacy" element={<LegalSettings page="privacy" />} />
                <Route path="licenses" element={<LegalSettings page="licenses" />} />
                <Route path="support" element={<LegalSettings page="support" />} />
              </Route>
            </Route>
          </Route>
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </UiProvider>
  );
}
