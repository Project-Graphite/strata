import { Injectable, Logger, OnModuleInit } from '@nestjs/common';
import { MaintenanceScheduler } from '../jobs/maintenance.scheduler';
import { PrismaService } from '../prisma/prisma.service';
import { dateText, dateValue } from '../recurrence/dates';

export const ratesUrl = 'https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml';
export const egyptRatesUrl = 'https://www.cbe.org.eg/en/economic-research/statistics/cbe-exchange-rates';
export const egyptFallbackUrl = 'https://open.er-api.com/v6/latest/EUR';
const refreshAfterMs = 12 * 60 * 60 * 1000;

export type RateTable = Map<string, number>;
type PublishedRate = { publishedOn: string; perEuro: number };

export class RateHistory extends Map<string, number> {
  constructor(private readonly published: Map<string, PublishedRate[]>) {
    super([...published].map(([currency, rates]) => [currency, rates.at(-1)!.perEuro]));
  }

  on(day: string, currency: string) {
    const rates = this.published.get(currency);
    if (!rates) return undefined;
    let [low, high] = [0, rates.length];
    while (low < high) {
      const middle = (low + high) >> 1;
      if (rates[middle]!.publishedOn <= day) low = middle + 1;
      else high = middle;
    }
    return (rates[low - 1] ?? rates.at(-1)!).perEuro;
  }
}

export function parseRates(xml: string) {
  const publishedOn = xml.match(/<Cube\s+time=['"](\d{4}-\d{2}-\d{2})['"]/)?.[1];
  const rates = [...xml.matchAll(/<Cube\s+currency=['"]([A-Z]{3})['"]\s+rate=['"]([\d.]+)['"]/g)]
    .map(([, currency, rate]) => ({ currency: currency!, perEuro: Number(rate) }))
    .filter(({ perEuro }) => Number.isFinite(perEuro) && perEuro > 0);
  if (!publishedOn || rates.length === 0) throw new Error('The ECB rates file had no rates');
  return { publishedOn, rates: [...rates, { currency: 'EUR', perEuro: 1 }] };
}

const outsideEcb = { SAR: 'Saudi Riyal', KWD: 'Kuwaiti Dinar', AED: 'UAE Dirham', BHD: 'Bahraini Dinar', OMR: 'Omani Riyal', QAR: 'Qatari Riyal', JOD: 'Jordanian Dinar' };

export function parseEgyptRates(html: string) {
  const day = html.match(/Rates for Date:\s*(\d{2})\/(\d{2})\/(\d{4})/);
  const poundsFor = (name: string) => {
    const row = html.match(new RegExp(String.raw`>\s*${name}\s*</td>\s*<td[^>]*>\s*([\d.]+)\s*</td>\s*<td[^>]*>\s*([\d.]+)\s*<`));
    return row ? (Number(row[1]) + Number(row[2])) / 2 : NaN;
  };
  const perEuro = poundsFor('Euro');
  if (!day || !(perEuro > 0)) throw new Error('The CBE rates page had no euro rate');
  const others = Object.entries(outsideEcb).flatMap(([currency, name]) => {
    const pounds = poundsFor(name);
    return pounds > 0 ? [{ currency, perEuro: perEuro / pounds }] : [];
  });
  return { publishedOn: `${day[3]}-${day[2]}-${day[1]}`, rates: [{ currency: 'EGP', perEuro }, ...others] };
}

export function parseOpenRates(json: string) {
  const feed = JSON.parse(json) as { result?: string; time_last_update_unix?: number; rates?: Record<string, number> };
  const perEuro = feed.rates?.EGP ?? NaN;
  if (feed.result !== 'success' || !feed.time_last_update_unix || !(perEuro > 0)) throw new Error('The open.er-api.com feed had no Egyptian pound rate');
  const others = Object.keys(outsideEcb).flatMap((currency) => (feed.rates![currency]! > 0 ? [{ currency, perEuro: feed.rates![currency]! }] : []));
  return { publishedOn: dateText(new Date(feed.time_last_update_unix * 1000)), rates: [{ currency: 'EGP', perEuro }, ...others] };
}

type Feed = { name: string; url: string; headers: Record<string, string>; read: typeof parseRates };

const sources: { marker: string; feeds: Feed[] }[] = [
  { marker: 'EUR', feeds: [{ name: 'ECB', url: ratesUrl, headers: {}, read: parseRates }] },
  {
    marker: 'EGP',
    feeds: [
      {
        name: 'CBE',
        url: egyptRatesUrl,
        headers: { 'user-agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36' },
        read: parseEgyptRates,
      },
      { name: 'open.er-api.com', url: egyptFallbackUrl, headers: {}, read: parseOpenRates },
    ],
  },
];

export const ratesSourcesOf = (sources: Map<string, string>, currencies: string[]) =>
  [...new Set(currencies.filter((currency) => currency !== 'EUR').map((currency) => sources.get(currency) ?? 'ECB'))].sort();

const knownDigits = new Map<string, number>();

export function fractionDigits(currency: string) {
  const known = knownDigits.get(currency);
  if (known !== undefined) return known;
  const digits = new Intl.NumberFormat('en', { style: 'currency', currency }).resolvedOptions().maximumFractionDigits ?? 2;
  knownDigits.set(currency, digits);
  return digits;
}

export function convertMinor(amountMinor: number, from: string, to: string, rates: RateTable, day?: string) {
  const perEuro = (currency: string) => (day && rates instanceof RateHistory ? rates.on(day, currency) : rates.get(currency));
  const fromRate = perEuro(from);
  const toRate = perEuro(to);
  if (fromRate === undefined || toRate === undefined) return null;
  const major = amountMinor / 10 ** fractionDigits(from);
  return Math.round((major / fromRate) * toRate * 10 ** fractionDigits(to));
}

export function shownIn(currency: string, rates: RateTable) {
  const missing = new Set<string>();
  const shown = (amountMinor: number | bigint, from: string, day?: string) => {
    if (from === currency) return Number(amountMinor);
    const converted = convertMinor(Number(amountMinor), from, currency, rates, day);
    if (converted === null) missing.add(from);
    return converted ?? 0;
  };
  return { shown, missing: () => [...missing].sort() };
}

@Injectable()
export class ExchangeRatesService implements OnModuleInit {
  private readonly logger = new Logger(ExchangeRatesService.name);
  private loaded?: { version: string; table: Awaited<ReturnType<ExchangeRatesService['load']>> };

  constructor(
    private readonly prisma: PrismaService,
    private readonly maintenance: MaintenanceScheduler,
  ) {}

  onModuleInit() {
    this.maintenance.register((now) => this.refresh(now));
  }

  async refresh(now: Date) {
    for (const source of sources) await this.refreshFrom(source, now);
  }

  private async refreshFrom({ marker, feeds }: (typeof sources)[number], now: Date) {
    const latest = await this.prisma.exchangeRate.findFirst({ where: { currency: marker }, orderBy: { updatedAt: 'desc' }, select: { updatedAt: true } });
    if (latest && now.getTime() - latest.updatedAt.getTime() < refreshAfterMs) return;
    for (const feed of feeds) {
      const read = await this.readFeed(feed);
      if (!read) continue;
      await this.prisma.$transaction(
        read.rates.map(({ currency, perEuro }) => {
          const publishedOn = dateValue(read.publishedOn);
          return this.prisma.exchangeRate.upsert({
            where: { currency_publishedOn: { currency, publishedOn } },
            create: { currency, perEuro, publishedOn, source: feed.name },
            update: { perEuro, source: feed.name },
          });
        }),
      );
      return;
    }
    this.logger.warn(`Could not refresh the ${marker} rates from ${feeds.map((feed) => feed.name).join(' or ')}; trying again on the next run`);
  }

  private async readFeed({ name, url, headers, read }: Feed) {
    const response = await fetch(url, { headers, signal: AbortSignal.timeout(10_000) }).catch((error: Error) => error);
    if (response instanceof Error || !response.ok) {
      this.logger.warn(`Could not reach the ${name} rates`);
      return null;
    }
    try {
      return read(await response.text());
    } catch (error) {
      this.logger.warn(`Could not read the ${name} rates: ${(error as Error).message}`);
      return null;
    }
  }

  async table() {
    const [{ version }] = await this.prisma.$queryRaw<[{ version: string }]>`SELECT concat(count(*), ' ', max(updated_at)) AS version FROM exchange_rates`;
    if (this.loaded?.version !== version) this.loaded = { version, table: await this.load() };
    return this.loaded.table;
  }

  private async load() {
    const rows = await this.prisma.exchangeRate.findMany({ orderBy: { publishedOn: 'asc' }, select: { currency: true, perEuro: true, publishedOn: true, source: true } });
    const published = new Map<string, PublishedRate[]>();
    for (const { currency, perEuro, publishedOn } of rows) {
      const rate = { publishedOn: dateText(publishedOn), perEuro };
      const earlier = published.get(currency);
      if (earlier) earlier.push(rate);
      else published.set(currency, [rate]);
    }
    return {
      rates: new RateHistory(published),
      sources: new Map(rows.map((row) => [row.currency, row.source])),
      publishedOn: rows.length ? dateText(rows.at(-1)!.publishedOn) : null,
    };
  }
}
