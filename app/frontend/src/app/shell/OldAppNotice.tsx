import { ButtonAnchor, UiProvider, type UiLinkProps } from '../../ui';
import { androidReleaseUrl } from '../../shared/lib/android-app';

function PlainLink({ href, ...props }: UiLinkProps) {
  return <a href={href} {...props} />;
}

export function OldAppNotice() {
  return (
    <UiProvider link={PlainLink}>
      <main className="grid min-h-dvh content-center justify-items-center gap-4 p-6 text-center">
        <h1 className="page-heading">The new Strata app is out</h1>
        <p className="m-0 max-w-narrow text-body text-muted">This version has been replaced. Install the new app over it to keep using Strata on your phone.</p>
        <ButtonAnchor href={androidReleaseUrl} label="Download the new app" large primary />
      </main>
    </UiProvider>
  );
}
