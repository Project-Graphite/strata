import { describe, expect, it } from 'vitest';
import { convertMinor, RateHistory, parseEgyptRates, parseOpenRates, parseRates, ratesSourcesOf } from '../src/exchange-rates/exchange-rates.service';

const xml = `<gesmes:Envelope><Cube><Cube time='2026-10-05'>
  <Cube currency='USD' rate='1.1204'/><Cube currency='JPY' rate='177.28'/><Cube currency='GBP' rate='0.84720'/>
</Cube></Cube></gesmes:Envelope>`;

describe('ECB reference rates', () => {
  it('reads the date and every rate, and adds the euro', () => {
    expect(parseRates(xml)).toEqual({
      publishedOn: '2026-10-05',
      rates: [
        { currency: 'USD', perEuro: 1.1204 },
        { currency: 'JPY', perEuro: 177.28 },
        { currency: 'GBP', perEuro: 0.8472 },
        { currency: 'EUR', perEuro: 1 },
      ],
    });
    expect(() => parseRates('<html>maintenance</html>')).toThrow('no rates');
  });

  it('converts between currencies with different minor units', () => {
    const rates = new Map(parseRates(xml).rates.map(({ currency, perEuro }) => [currency, perEuro]));
    expect(convertMinor(1000, 'EUR', 'GBP', rates)).toBe(847);
    expect(convertMinor(11_204, 'USD', 'EUR', rates)).toBe(10_000);
    expect(convertMinor(1000, 'GBP', 'JPY', rates)).toBe(2093);
    expect(convertMinor(17_728, 'JPY', 'EUR', rates)).toBe(10_000);
    expect(convertMinor(1000, 'CHF', 'EUR', rates)).toBeNull();
  });
});

describe('CBE official rates', () => {
  it('reads the euro row as the Egyptian pound mid rate', () => {
    const html = `<p class="table-desc">CBE Official Exchange rates and prices are expressed in pounds. <br />
      Rates for Date: 14/10/2026</p><table><tbody>
      <tr><td class="table-cell">US Dollar</td><td class="table-cell">53.0417</td><td class="table-cell">53.1817</td></tr>
      <tr><td class="table-cell">
        Euro
      </td><td class="table-cell">
        59.3484
      </td><td class="table-cell">
        59.5103
      </td></tr></tbody></table>`;
    expect(parseEgyptRates(html)).toEqual({ publishedOn: '2026-10-14', rates: [{ currency: 'EGP', perEuro: 59.42935 }] });
    expect(() => parseEgyptRates('The requested URL was rejected.')).toThrow('no euro rate');
  });
});

describe('open.er-api.com fallback for the Egyptian pound', () => {
  it('reads the pound against the euro and dates it from the last update', () => {
    const feed = JSON.stringify({ result: 'success', base_code: 'EUR', time_last_update_unix: 1_791_936_001, rates: { EUR: 1, EGP: 59.71, USD: 1.12 } });
    expect(parseOpenRates(feed)).toEqual({ publishedOn: '2026-10-14', rates: [{ currency: 'EGP', perEuro: 59.71 }] });
    expect(() => parseOpenRates(JSON.stringify({ result: 'error', 'error-type': 'quota-reached' }))).toThrow('no Egyptian pound rate');
    expect(() => parseOpenRates('<html>down</html>')).toThrow();
  });
});

describe('currencies the ECB leaves out', () => {
  it('reads the Gulf and Jordanian currencies from the CBE page and from the fallback', () => {
    const row = (name: string, buy: string, sell: string) => `<tr><td class="c">\n ${name}\n </td><td class="c">\n ${buy}\n </td><td class="c">\n ${sell}\n </td></tr>`;
    const { rates } = parseEgyptRates(`<p>Rates for Date: 23/12/2026</p><table>${row('Euro', '60.0000', '60.0000')}${row('Saudi Riyal', '14.0000', '16.0000')}${row('Kuwaiti Dinar', '150.0000', '150.0000')}</table>`);
    expect(rates).toEqual([
      { currency: 'EGP', perEuro: 60 },
      { currency: 'SAR', perEuro: 4 },
      { currency: 'KWD', perEuro: 0.4 },
    ]);
    const feed = JSON.stringify({ result: 'success', base_code: 'EUR', time_last_update_unix: 1_791_936_001, rates: { EUR: 1, EGP: 59.71, AED: 4.1, JOD: 0.79 } });
    expect(parseOpenRates(feed).rates).toEqual([
      { currency: 'EGP', perEuro: 59.71 },
      { currency: 'AED', perEuro: 4.1 },
      { currency: 'JOD', perEuro: 0.79 },
    ]);
  });
});

describe('rates by day', () => {
  it('uses the last rate published by that day, and the latest one for days before the first', () => {
    const rates = new RateHistory(
      new Map([
        ['EUR', [{ publishedOn: '2026-01-01', perEuro: 1 }]],
        ['EGP', [{ publishedOn: '2026-01-05', perEuro: 40 }, { publishedOn: '2026-01-10', perEuro: 50 }, { publishedOn: '2026-02-01', perEuro: 60 }]],
      ]),
    );
    expect(['2025-06-01', '2026-01-05', '2026-01-09', '2026-01-10', '2026-03-01'].map((day) => convertMinor(100, 'EUR', 'EGP', rates, day))).toEqual([6000, 4000, 4000, 5000, 6000]);
    expect(convertMinor(100, 'EUR', 'EGP', rates)).toBe(6000);
    expect(convertMinor(100, 'EUR', 'KWD', rates, '2026-01-05')).toBeNull();
  });
});

describe('where the rates came from', () => {
  it('names each source once, leaving out the euro base', () => {
    const sources = new Map([['EUR', 'ECB'], ['USD', 'ECB'], ['EGP', 'open.er-api.com']]);
    expect(ratesSourcesOf(sources, ['EGP', 'USD', 'EUR'])).toEqual(['ECB', 'open.er-api.com']);
    expect(ratesSourcesOf(sources, ['EUR'])).toEqual([]);
    expect(ratesSourcesOf(new Map([['EGP', 'CBE']]), ['EGP'])).toEqual(['CBE']);
  });
});
