import { useEffect } from 'react';
import { ButtonLink, EmptyState, Kbd } from '../../ui';
import { useAuth } from '../session/auth';
import { enabledApps } from '../navigation/apps';
import { Page } from './Page';

export function NotFoundPage() {
  const { user } = useAuth();
  const signedIn = Boolean(user);
  useEffect(() => {
    const robots = Object.assign(document.createElement('meta'), { name: 'robots', content: 'noindex' });
    document.head.append(robots);
    return () => robots.remove();
  }, []);
  return (
    <Page title="Page not found" titleHidden>
      <EmptyState
        action={
          <>
            <ButtonLink label="Go home" primary to="/" />
            {signedIn ? enabledApps(user).slice(0, 4).map((area) => <ButtonLink key={area.href} label={area.label} to={area.href} />) : <ButtonLink label="Sign in" to="/login" />}
          </>
        }
        icon="compass"
        title="This page doesn’t exist"
        variant="page"
      >
        <p>The link may be wrong, or the page may have moved or been deleted.</p>
        {signedIn && (
          <p className="mt-2">
            Press <Kbd>Ctrl</Kbd> <Kbd>K</Kbd> to search your workspace.
          </p>
        )}
      </EmptyState>
    </Page>
  );
}
