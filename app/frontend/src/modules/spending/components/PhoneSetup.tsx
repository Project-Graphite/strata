import { useState } from 'react';
import { Button, Copyable, Dialog, DialogActions, FormDialog, Hint, TextLink } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { androidReleaseUrl } from '../../../shared/lib/android-app';
import type { TwoStepStatus } from '../../settings/pages/SettingsLayout';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { required, useFormErrors } from '../../../shared/lib/validation';
import { ProofFields, proofFrom } from '../../../shared/components/ProofFields';

const forwarderUrl = 'https://f-droid.org/packages/tech.bogomolov.incomingsmsgateway/';
const notificationForwarderUrl = 'https://f-droid.org/packages/life.andre.message487/';

const proofRules = (twoStep: boolean) => ({ password: [required('Enter your password to confirm.')], ...(twoStep ? { code: [required('Enter a code to confirm.')] } : {}) });

export function PhoneSetup({ onClose }: { onClose: () => void }) {
  const auth = useAuth();
  const twoStep = useResource<TwoStepStatus>('/me/two-step', true);
  const saving = useAction();
  const form = useFormErrors();
  const [token, setToken] = useState('');

  if (token) {
    return (
      <Dialog dismissible={false} onClose={onClose} title="Connect your phone">
        <div className="mt-5 grid gap-4 text-body text-ink">
          <ol className="m-0 grid gap-2 pl-5">
            <li>
              Install{' '}
              <a href={forwarderUrl} rel="noreferrer" target="_blank">
                Incoming SMS to URL forwarder
              </a>{' '}
              for texts, or{' '}
              <a href={notificationForwarderUrl} rel="noreferrer" target="_blank">
                Message487
              </a>{' '}
              for app notifications. Both are on F-Droid.
            </li>
            <li>Add a rule for each bank, wallet or payment app, with the address and header below.</li>
          </ol>
          <Copyable label="Address" value={`${window.location.origin}/api/v1/me/captures`} />
          <Copyable label="Header" value={JSON.stringify({ Authorization: `Bearer ${token}` })} />
          <p className="m-0 text-muted">The token is shown once and can only send messages. Revoke it in Settings → Developer.</p>
          <DialogActions>
            <Button label="Done" large onClick={onClose} primary />
          </DialogActions>
        </div>
      </Dialog>
    );
  }

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel="Creating…"
      onClose={onClose}
      onSubmit={(target) => {
        if (!form.check(target, proofRules(Boolean(twoStep.data?.enabled)))) return;
        void saving.run(async () => {
          const created = await auth.request<{ token: string }>('/me/tokens', {
            method: 'POST',
            body: JSON.stringify({ name: 'Phone texts', scopes: ['spending:capture'], expiresInDays: 90, ...proofFrom(target) }),
          });
          setToken(created.token);
          return '';
        }, 'Could not create the phone token');
      }}
      submitLabel="Create phone token"
      title="Connect your phone"
    >
      <Hint>
        <TextLink external href={androidReleaseUrl}>
          Strata for Android
        </TextLink>{' '}
        can record bank texts and payment notifications automatically. In Settings, open Bank messages and connect your phone. Only create a token here for a separate forwarding app.
      </Hint>
      <ProofFields form={form} twoStep={Boolean(twoStep.data?.enabled)} />
    </FormDialog>
  );
}
