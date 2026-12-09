import { useState } from 'react';
import { Button, Choice, Dialog, DialogActions, errorMessage, Hint, toggled } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { merchantKey, suggestRecurring } from '../statement';
import { cycleLabel, money, toMinor, type Subscription } from '../subscriptions';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { useStatementFile } from './StatementFile';
import { CurrencyField } from '../../../shared/components/CurrencyField';

export function StatementImport({ defaultCurrency, onClose, onAdded }: { defaultCurrency: string; onClose: () => void; onAdded: () => void }) {
  const auth = useAuth();
  const adding = useAction();
  const [currency, setCurrency] = useState(defaultCurrency);
  const statement = useStatementFile(setCurrency);
  const [skipped, setSkipped] = useState<Set<string>>(new Set());
    const existing = useResource<Subscription[]>(`/me/subscriptions`, true);
  const tracked = new Set((existing.data ?? []).map((subscription) => merchantKey(subscription.name)));
  const charges = statement.charges;
  const suggestions = suggestRecurring(charges);
  const chosen = suggestions.filter((suggestion) => !tracked.has(suggestion.key) && !skipped.has(suggestion.key));

  return (
    <Dialog onClose={onClose} title="Import subscriptions from a statement">
      <div className="mt-5 grid gap-4">
        <Hint>Choose a CSV export or a PDF statement from your bank, card or wallet. It is read on this device, and only the subscriptions you keep are saved.</Hint>
        {statement.picker}
        {statement.loaded && (
          <>
            {statement.columns}
            <Hint>
              {charges.length} charge{charges.length === 1 ? '' : 's'} read · {suggestions.length} look{suggestions.length === 1 ? 's' : ''} recurring
            </Hint>
            {suggestions.length > 0 && (
              <ul className="panel-rows">
                {suggestions.map((suggestion) => {
                  const known = tracked.has(suggestion.key);
                  return (
                    <Choice
                      checked={!known && !skipped.has(suggestion.key)}
                      detail={[`${money(toMinor(String(suggestion.amount), currency), currency)} ${cycleLabel(suggestion.repeatRule)}`, `${suggestion.count} charges`, known && 'already tracked']
                        .filter(Boolean)
                        .join(' · ')}
                      disabled={known}
                      key={suggestion.key}
                      label={suggestion.name}
                      onToggle={() => setSkipped((current) => toggled(current, suggestion.key))}
                    />
                  );
                })}
              </ul>
            )}
            <div className="grid gap-4 sm:grid-cols-2">
              <CurrencyField onChange={setCurrency} value={currency} />
            </div>
          </>
        )}
        <DialogActions>
          <Button disabled={adding.busy} label="Cancel" large onClick={onClose} />
          <Button
            disabled={chosen.length === 0 || adding.busy}
            label={adding.busy ? 'Adding…' : `Add ${chosen.length} subscription${chosen.length === 1 ? '' : 's'}`}
            large
            onClick={() =>
              void adding
                .run(async () => {
                  if (!/^[A-Z]{3}$/.test(currency)) throw new Error('Currencies are three-letter codes such as EUR or USD.');
                  let added = 0;
                  try {
                    for (const suggestion of chosen) {
                      await auth.request(`/me/subscriptions`, {
                        method: 'POST',
                        body: JSON.stringify({
                          name: suggestion.name,
                          amountMinor: toMinor(String(suggestion.amount), currency),
                          currency,
                          repeatRule: suggestion.repeatRule,
                          startDate: suggestion.lastDate,
                          category: suggestion.category,
                          ...(suggestion.cancelUrl ? { cancelUrl: suggestion.cancelUrl } : {}),
                        }),
                      });
                      added += 1;
                    }
                  } catch (reason) {
                    if (!added) throw reason;
                    onAdded();
                    existing.reload();
                    throw new Error(`Added ${added} of ${chosen.length} subscriptions. ${errorMessage(reason, 'Could not add the rest.')}`);
                  }
                  onAdded();
                  return `Added ${chosen.length} subscription${chosen.length === 1 ? '' : 's'}.`;
                }, 'Could not add the subscriptions')
                .then((done) => done && onClose())
            }
            primary
          />
        </DialogActions>
      </div>
    </Dialog>
  );
}
