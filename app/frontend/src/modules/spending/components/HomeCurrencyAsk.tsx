import { useState } from 'react';
import { Button, Card } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { CurrencyField } from '../../../shared/components/CurrencyField';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';

export function HomeCurrencyAsk({ onSaved }: { onSaved: () => void }) {
  const auth = useAuth();
  const saving = useAction();
  const me = useResource<{ homeCurrency: string | null }>('/me', true);
  const unset = me.data?.homeCurrency === null;
  const history = useResource<{ count: number }>(unset ? '/me/transactions?limit=1' : null, true);
  const subscriptions = useResource<{ totals: unknown[] }>(unset ? '/subscriptions/summary' : null, true);
  const worth = useResource<{ assets: unknown[]; installmentsMinor: number }>(unset ? '/me/net-worth' : null, true);
  const currencies = useResource<{ currencies: string[] }>(unset ? '/exchange-rates' : null, true);
  const [currency, setCurrency] = useState('');

  if (!unset || history.data?.count !== 0 || subscriptions.data?.totals.length !== 0 || worth.data?.assets.length !== 0 || worth.data.installmentsMinor !== 0) {
    return null;
  }

  return (
    <Card className="gap-4" padding="md">
      <div className="grid gap-1">
        <h2 className="m-0 text-h2">Choose your home currency</h2>
        <p className="m-0 text-small text-muted">Totals are shown in it. You can change it later in Settings, under Preferences.</p>
      </div>
      <CurrencyField codes={currencies.data?.currencies} label="Home currency" noneLabel="Choose a currency" onChange={setCurrency} value={currency} />
      <div>
        <Button
          disabled={!currency || saving.busy}
          label={saving.busy ? 'Saving…' : 'Save currency'}
          onClick={() =>
            void saving.run(async () => {
              const saved = await auth.request<{ homeCurrency: string | null }>('/me', { method: 'PATCH', body: JSON.stringify({ homeCurrency: currency }) });
              me.mutate(() => saved);
              onSaved();
              return `Totals are now shown in ${currency}.`;
            }, 'Could not save your home currency')
          }
          primary
        />
      </div>
    </Card>
  );
}
