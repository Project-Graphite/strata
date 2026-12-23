import { useState } from 'react';
import { Button, Checkbox, Copyable, Dialog, DialogActions, Fieldset, FormDialog, Hint, TextField, TextLink } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { androidReleaseUrl } from '../../../shared/lib/android-app';
import type { TwoStepStatus } from '../../settings/pages/SettingsLayout';
import type { MoneyAccount } from '../spending';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { required, useFormErrors } from '../../../shared/lib/validation';
import { ProofFields, proofFrom } from '../../../shared/components/ProofFields';

const forwarderUrl = 'https://f-droid.org/packages/tech.bogomolov.incomingsmsgateway/';
const notificationForwarderUrl = 'https://f-droid.org/packages/life.andre.message487/';
const prefsPrefix = 'strata-capture-prefs:';
const digitalAppOptions = [
  { id: 'instapay', label: 'InstaPay', hint: 'Instant transfers and IPN notifications' },
  { id: 'nsave', label: 'nSave', hint: 'Card spend, transfers and multi-currency deposits' },
  { id: 'paypal', label: 'PayPal', hint: 'Online payments, transfers and refunds' },
] as const;

type DigitalAppId = (typeof digitalAppOptions)[number]['id'];

const proofRules = (twoStep: boolean) => ({ password: [required('Enter your password to confirm.')], ...(twoStep ? { code: [required('Enter a code to confirm.')] } : {}) });
const parseChatList = (value: string) => [...new Set(value.split(',').map((part) => part.trim()).filter(Boolean))];

function loadCapturePreferences(userId: string, accountSenders: string[]): { allowedChats: string[]; enabledApps: DigitalAppId[] } {
  const defaultChats = [...new Set(accountSenders.map((sender) => sender.trim()).filter(Boolean))];
  const defaultApps: DigitalAppId[] = ['instapay', 'nsave', 'paypal'];
  try {
    const raw = localStorage.getItem(`${prefsPrefix}${userId}`);
    if (!raw) return { allowedChats: defaultChats, enabledApps: defaultApps };
    const parsed = JSON.parse(raw) as { allowedChats?: unknown; enabledApps?: unknown };
    const allowedChats = Array.isArray(parsed.allowedChats)
      ? [...new Set([...parsed.allowedChats.map((chat) => String(chat).trim()).filter(Boolean), ...defaultChats])]
      : defaultChats;
    const enabledApps = Array.isArray(parsed.enabledApps)
      ? parsed.enabledApps.filter((app): app is DigitalAppId => digitalAppOptions.some((option) => option.id === app))
      : defaultApps;
    return { allowedChats, enabledApps };
  } catch {
    return { allowedChats: defaultChats, enabledApps: defaultApps };
  }
}

function saveCapturePreferences(userId: string, prefs: { allowedChats: string[]; enabledApps: DigitalAppId[] }) {
  try {
    localStorage.setItem(`${prefsPrefix}${userId}`, JSON.stringify(prefs));
  } catch {
    return;
  }
}

export function PhoneSetup({ accounts = [], onClose }: { accounts?: MoneyAccount[]; onClose: () => void }) {
  const auth = useAuth();
  const userId = auth.user!.id;
  const twoStep = useResource<TwoStepStatus>('/me/two-step', true);
  const saving = useAction();
  const form = useFormErrors();
  const accountSenders = accounts.flatMap((account) => account.senders);
  const initialPrefs = loadCapturePreferences(userId, accountSenders);
  const [chatsText, setChatsText] = useState(() => initialPrefs.allowedChats.join(', '));
  const [enabledApps, setEnabledApps] = useState<DigitalAppId[]>(initialPrefs.enabledApps);
  const [token, setToken] = useState('');
  const endpointUrl = `${window.location.origin}/api/v1/me/captures`;
  const allowedSources = [...new Set([...parseChatList(chatsText), ...digitalAppOptions.filter((option) => enabledApps.includes(option.id)).map((option) => option.label)])];

  const toggleApp = (appId: DigitalAppId, checked: boolean) => {
    setEnabledApps((current) => (checked ? [...new Set([...current, appId])] : current.filter((item) => item !== appId)));
  };

  if (token) {
    return (
      <Dialog dismissible={false} onClose={onClose} title="Connect your phone">
        <div className="mt-5 grid gap-4 text-body text-ink">
          <ol className="m-0 grid gap-2 pl-5">
            <li>
              Use{' '}
              <a href={forwarderUrl} rel="noreferrer" target="_blank">
                Incoming SMS to URL forwarder
              </a>{' '}
              and{' '}
              <a href={notificationForwarderUrl} rel="noreferrer" target="_blank">
                Message487
              </a>{' '}
              from F-Droid to forward SMS chats and app notifications from InstaPay, nSave and PayPal.
            </li>
            <li>Filter SMS by your specific bank or wallet chat names, and enable notifications for InstaPay, nSave and PayPal.</li>
            <li>Paste the webhook URL and header below into the forwarder rule.</li>
          </ol>
          <Copyable label="Webhook URL" value={endpointUrl} />
          <Copyable label="Headers" value={JSON.stringify({ Authorization: `Bearer ${token}` })} />
          {allowedSources.length > 0 && <Copyable label="Allowed chats & apps" value={allowedSources.join(', ')} />}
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
        const nextChats = parseChatList(chatsText);
        saveCapturePreferences(userId, { allowedChats: nextChats, enabledApps });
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
        records bank texts and payment notifications by itself: install it and turn on capture there. A token is only needed for another forwarding app.
      </Hint>
      <TextField
        autoComplete="off"
        label="Specific SMS chats (optional)"
        name="allowedChats"
        onChange={(event) => setChatsText(event.target.value)}
        value={chatsText}
      />
      <Fieldset legend="Digital transaction apps (non-SMS notifications)">
        {digitalAppOptions.map((app) => (
          <Checkbox
            checked={enabledApps.includes(app.id)}
            key={app.id}
            label={
              <span className="grid">
                <span>{app.label}</span>
                <span className="text-small text-muted">{app.hint}</span>
              </span>
            }
            onChange={(event) => toggleApp(app.id, event.target.checked)}
          />
        ))}
      </Fieldset>
      <ProofFields form={form} twoStep={Boolean(twoStep.data?.enabled)} />
    </FormDialog>
  );
}
