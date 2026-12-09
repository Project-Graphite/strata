import { useEffect, useRef, useState } from 'react';
import { PlainButton, SnackbarContent } from '../../ui';

export function UpdatePrompt() {
  const [waiting, setWaiting] = useState<ServiceWorker>();
  const reloading = useRef(false);

  useEffect(() => {
    if (!import.meta.env.PROD || !('serviceWorker' in navigator)) return;
    const { serviceWorker } = navigator;
    const offer = (worker: ServiceWorker | null) => {
      if (worker && serviceWorker.controller) setWaiting(worker);
    };
    const registered = serviceWorker.register('/sw.js');
    registered
      .then((registration) => {
        offer(registration.waiting);
        registration.addEventListener('updatefound', () => {
          const installing = registration.installing;
          installing?.addEventListener('statechange', () => installing.state === 'installed' && offer(installing));
        });
      })
      .catch(() => undefined);
    const checkForUpdate = () => {
      if (document.visibilityState === 'visible') registered.then((registration) => registration.update()).catch(() => undefined);
    };
    const reload = () => reloading.current && window.location.reload();
    serviceWorker.addEventListener('controllerchange', reload);
    document.addEventListener('visibilitychange', checkForUpdate);
    return () => {
      serviceWorker.removeEventListener('controllerchange', reload);
      document.removeEventListener('visibilitychange', checkForUpdate);
    };
  }, []);

  if (!waiting) return null;
  return (
    <div className="snackbar-region update-prompt" role="status">
      <SnackbarContent
        action={
          <PlainButton
            color="inherit"
            onClick={() => {
              reloading.current = true;
              waiting.postMessage('activate');
            }}
            size="small"
          >
            Reload
          </PlainButton>
        }
        className="pointer-events-auto"
        message="A new version of Strata is ready."
        role="none"
      />
    </div>
  );
}
