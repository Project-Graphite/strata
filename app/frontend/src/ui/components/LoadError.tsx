import { Banner } from './Banner';
import { TextButton } from './Button';
import { ErrorState } from './ErrorState';

export function LoadError({ compact = false, error, onRetry }: { compact?: boolean; error: string; onRetry: () => void }) {
  if (compact) {
    return (
      <Banner action={<TextButton label="Try again" onClick={onRetry} />} tone="danger">
        {error}
      </Banner>
    );
  }
  return (
    <ErrorState onRetry={onRetry} title="Content unavailable">
      {error}
    </ErrorState>
  );
}
