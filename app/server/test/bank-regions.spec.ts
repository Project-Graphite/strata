import { describe, expect, it } from 'vitest';
import { parseMessage } from '../src/spending/capture/sms-parser';

describe('Bank messages beyond Egypt', () => {
  it('reads every ISO currency code', () => {
    for (const currency of Intl.supportedValuesOf('currency')) {
      expect(parseMessage('Bank', `Your card **1234 was charged for ${currency} 250 at SAMPLE STORE`), currency).toMatchObject({ currency, amount: 250, merchant: 'SAMPLE STORE' });
    }
    expect(parseMessage('Bank', 'CHF250.50 was debited from your card')).toMatchObject({ currency: 'CHF', amount: 250.5 });
    expect(parseMessage('Bank', 'Your card was charged 90.00 INR at SAMPLE STORE')).toMatchObject({ currency: 'INR', amount: 90 });
  });

  it('keeps a merchant whose name starts like a code and ignores ordinary words', () => {
    expect(parseMessage('Bank', 'Your card **1234 was charged for USD 5.00 at ALL SPORTS')).toMatchObject({ merchant: 'ALL SPORTS', amount: 5 });
    expect(parseMessage('Bank', 'You paid EGP 40.00 at try 2 win cafe')).toMatchObject({ currency: 'EGP', amount: 40 });
  });

  it('ignores a request for money in any currency', () => {
    expect(parseMessage('Bank', 'SAMPLE NAME requested INR 500')).toEqual({ kind: 'ignored', reason: 'notice' });
  });

  it('matches the banks of the chosen regions only, and international services always', () => {
    const cib = 'Payment of EGP 5,000.00 has been received for your credit card ending with 1234 on 18/10/26';

    expect(parseMessage('CIB', cib)).toMatchObject({ institution: 'CIB', templateId: 'cib-card-payment' });
    expect(parseMessage('CIB', cib, null, ['EG'])).toMatchObject({ institution: 'CIB', templateId: 'cib-card-payment' });
    expect(parseMessage('CIB', cib, null, [])).toMatchObject({ institution: null, templateId: null, amount: 5000, currency: 'EGP' });
    expect(parseMessage('PayPal', 'You paid USD 10.00 to SAMPLE STORE', null, [])).toMatchObject({ institution: expect.stringMatching(/paypal/i) });
  });
});
