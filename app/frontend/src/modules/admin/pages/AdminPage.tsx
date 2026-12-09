import { Button, ListRow, LoadError, Placeholder, TextField, timeAgo, Toggle } from '../../../ui';
import { isAdmin, useAuth } from '../../../shared/session/auth';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { NotFoundPage } from '../../../shared/components/NotFoundPage';
import { Page, Section } from '../../../shared/components/Page';
import { fileSize } from '../../files/files';
import { AvatarSkeleton, ButtonSkeleton, FieldSkeleton, RowsSkeleton, SkeletonLine, ToggleSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';
import { UserAvatar } from '../../../shared/components/UserAvatar';
import { required, useFormErrors, type Check } from '../../../shared/lib/validation';

interface SiteSettings {
  inviteOnly: boolean;
  fileQuotaMb: number;
}

interface Account {
  id: string;
  displayName: string;
  email: string;
  handle: string;
  role: 'member' | 'admin' | 'system_manager';
  verified: boolean;
  isActive: boolean;
  createdAt: string;
  usedBytes: number;
}

const quotaSize: Check = (value) => {
  if (!/^\d+$/.test(value.trim())) return 'Enter a whole number of megabytes.';
  const megabytes = Number(value);
  if (megabytes < 1) return 'Give everyone at least 1 MB.';
  return megabytes > 10_240 ? 'Keep storage at or below 10 GB each.' : undefined;
};

const roleNames ={ member: '', admin: 'Admin', system_manager: 'System manager' };

export function AdminPage() {
  const auth = useAuth();
  const admin = isAdmin(auth.user);
  const site = useResource<SiteSettings>('/site');
  const accounts = useResource<Account[]>(admin ? '/admin/users' : null, true);
  const saving = useAction();
  const quota = useAction();
  const form = useFormErrors();
  const [accountRows] = useRememberedShape('admin-accounts', accounts.data && [accounts.data.length], [4]);

  if (!admin) return <NotFoundPage />;
  if (site.error) {
    return (
      <Page title="Admin">
        <LoadError error={site.error} onRetry={site.reload} />
      </Page>
    );
  }

  return (
    <Page title="Admin">
      {site.data ? (
        <Section title="Site settings">
          <div className="panel-rows">
            <Toggle
              checked={site.data.inviteOnly}
              description="New accounts need an invite while this is on. People who already have an account aren’t affected."
              disabled={saving.busy}
              label="Invite-only sign-up"
              onChange={(inviteOnly) =>
                void saving.run(async () => {
                  const saved = await auth.request<SiteSettings>('/admin/site', {
                    method: 'PATCH',
                    body: JSON.stringify({ inviteOnly }),
                  });
                  site.mutate(() => saved);
                  return saved.inviteOnly ? 'Sign-up now needs an invite.' : 'Anyone can sign up again.';
                }, 'Could not save the setting')
              }
            />
          </div>
          <form
            className="settings-columns"
            noValidate
            onSubmit={(event) => {
              event.preventDefault();
              if (!form.check(event.currentTarget, { fileQuotaMb: [required('Enter a storage limit.'), quotaSize] })) return;
              const fileQuotaMb = Number(new FormData(event.currentTarget).get('fileQuotaMb'));
              void quota.run(async () => {
                const saved = await auth.request<SiteSettings>('/admin/site', {
                  method: 'PATCH',
                  body: JSON.stringify({ fileQuotaMb }),
                });
                site.mutate(() => saved);
                return `Everyone can now store up to ${saved.fileQuotaMb} MB.`;
              }, 'Could not save the storage limit');
            }}
          >
            <div className="grid gap-4 sm:grid-cols-2">
              <TextField
                {...form.field('fileQuotaMb')}
                defaultValue={site.data.fileQuotaMb}
                inputMode="numeric"
                label="File storage per person (MB)"
                max={10240}
                min={1}
                name="fileQuotaMb"
                type="number"
              />
            </div>
            <Button disabled={quota.busy} label={quota.busy ? 'Saving…' : 'Save changes'} large primary submit />
          </form>
        </Section>
      ) : (
        <Placeholder label="Loading the site settings">
          <Section title="Site settings">
            <div className="panel-rows">
              <ToggleSkeleton description />
            </div>
            <div className="settings-columns">
              <div className="grid gap-4 sm:grid-cols-2">
                <FieldSkeleton hint />
              </div>
              <ButtonSkeleton large width="w-32" />
            </div>
          </Section>
        </Placeholder>
      )}
      <Section
        description={accounts.data ? (accounts.data.length === 1 ? '1 account' : `${accounts.data.length} accounts`) : !accounts.error && <SkeletonLine width="w-20" />}
        title="People"
      >
        {accounts.error ? (
          <LoadError compact error={accounts.error} onRetry={accounts.reload} />
        ) : !accounts.data ? (
          <Placeholder label="Loading the accounts">
            <RowsSkeleton lead={<AvatarSkeleton />} rows={accountRows} />
          </Placeholder>
        ) : (
          <ul className="panel-rows">
            {accounts.data.map((account) => (
              <ListRow
                key={account.id}
                lead={<UserAvatar name={account.displayName} userId={account.id} />}
                meta={[
                  account.email,
                  `@${account.handle}`,
                  `joined ${timeAgo(account.createdAt)}`,
                  `${fileSize(account.usedBytes)} stored`,
                  !account.verified && 'not verified',
                  !account.isActive && 'deactivated',
                ]
                  .filter(Boolean)
                  .join(' · ')}
                title={[account.displayName, roleNames[account.role]].filter(Boolean).join(' · ')}
              />
            ))}
          </ul>
        )}
      </Section>
    </Page>
  );
}
