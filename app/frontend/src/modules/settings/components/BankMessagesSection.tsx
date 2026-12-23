import { LoadError, Toggle } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { Section } from '../../../shared/components/Page';

interface BankRegions {
  regions: string[];
  available: string[];
}

const countries = new Intl.DisplayNames('en', { type: 'region' });

export function BankMessagesSection() {
  const auth = useAuth();
  const banks = useResource<BankRegions>('/me/bank-regions', true);
  const saving = useAction();

  if (banks.error) return <LoadError error={banks.error} onRetry={banks.reload} />;
  if (!banks.data) return null;
  const { regions, available } = banks.data;

  return (
    <Section title="Bank messages">
      <div className="panel-rows">
        {available.map((region) => (
          <Toggle
            checked={regions.includes(region)}
            description="Reads messages from banks and wallets in this country with their own formats."
            disabled={saving.busy}
            key={region}
            label={`Banks in ${countries.of(region)}`}
            onChange={(chosen) =>
              void saving.run(async () => {
                const saved = await auth.request<BankRegions>('/me/bank-regions', {
                  method: 'PUT',
                  body: JSON.stringify({ regions: chosen ? [...regions, region] : regions.filter((other) => other !== region) }),
                });
                banks.mutate(() => saved);
                return 'Saved your banks.';
              }, 'Could not save your banks')
            }
          />
        ))}
      </div>
    </Section>
  );
}
