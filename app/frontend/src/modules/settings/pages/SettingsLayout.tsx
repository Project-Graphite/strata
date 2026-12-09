import type { TimeFormat } from '../../../shared/lib/time';
import type { ReactNode } from 'react';
import { Outlet, useLocation } from 'react-router';
import { ListRow } from '../../../ui';
import { CrashBoundary } from '../../../shared/components/CrashBoundary';
import { Page } from '../../../shared/components/Page';
import { SkeletonLine } from '../../../shared/components/Skeletons';
import { useNavigation, useSectionTabs } from '../../../shared/navigation/navigation';

export interface Me {
  id: string;
  email: string;
  handle: string;
  displayName: string;
  avatarId: string | null;
  timeZone: string;
  timeFormat: TimeFormat;
  tidySummary: boolean;
  weeklyReview: boolean;
  homeCurrency: string | null;
  weekStart: number;
  weekendDays: number[];
  monthStartDay: number;
  budgetsEnabled: boolean;
  emailKinds: string[];
  inboxMuted: string[];
  journalReminder: boolean;
  role: string;
}

export interface TwoStepStatus {
  enabled: boolean;
  recoveryCodesLeft: number;
}

export const legalPages = { terms: 'Terms', privacy: 'Privacy', licenses: 'Licences', support: 'Support' };

export function SettingsRows({ children }: { children: ReactNode }) {
  return <ul className="panel-rows">{children}</ul>;
}

export function SettingsRow({ action, children, label }: { action?: ReactNode; children?: ReactNode; label: ReactNode }) {
  return <ListRow meta={children} title={label} trail={action} />;
}

export function SettingsRowSkeleton({ action, detail = true, row = 0 }: { action?: ReactNode; detail?: boolean; row?: number }) {
  return (
    <SettingsRow action={action} label={<SkeletonLine width={row % 2 ? 'w-24' : 'w-32'} />}>
      {detail && <SkeletonLine width={row % 2 ? 'w-56 max-w-full' : 'w-72 max-w-full'} />}
    </SettingsRow>
  );
}

export function SettingsLayout() {
  const { pathname } = useLocation();
  return (
    <Page
      subpage={legalPages[pathname.split('/settings/legal/')[1] as keyof typeof legalPages]}
      tabs={useSectionTabs('settings')}
      title="Settings"
    >
      <div className="settings-tab">
        <CrashBoundary label={useNavigation().section?.label} resetKey={pathname}>
          <Outlet />
        </CrashBoundary>
      </div>
    </Page>
  );
}
