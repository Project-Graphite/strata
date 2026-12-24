import { formatDay } from '../../ui';
import { amountText } from '../../shared/lib/validation';

export interface Subscription {
  id: string;
  name: string;
  amountMinor: number;
  currency: string;
  repeatRule: string;
  startDate: string;
  nextRenewal: string;
  timeZone: string;
  trialEndsOn: string | null;
  noticeDays: number | null;
  category: string;
  paymentLabel: string | null;
  cancelUrl: string | null;
  supportUrl: string | null;
  usedBy: string | null;
  reminderDays: number | null;
  lastUsedOn: string | null;
  cancelledOn: string | null;
}

export const categories = [
  'streaming',
  'music',
  'software',
  'cloud',
  'news',
  'fitness',
  'utilities',
  'phone and internet',
  'insurance',
  'housing',
  'transport',
  'education',
  'other',
];

export const categoryLabel = (category: string) => category.charAt(0).toUpperCase() + category.slice(1);

export const billingCycles = [
  ['FREQ=MONTHLY', 'Monthly'],
  ['FREQ=YEARLY', 'Yearly'],
  ['FREQ=WEEKLY', 'Weekly'],
  ['FREQ=MONTHLY;INTERVAL=3', 'Every three months'],
  ['FREQ=MONTHLY;INTERVAL=6', 'Every six months'],
] as const;

const formats = new Map<string, Intl.NumberFormat>();

function formatOf(currency: string) {
  const known = formats.get(currency);
  if (known) return known;
  const format = new Intl.NumberFormat(undefined, { style: 'currency', currency });
  formats.set(currency, format);
  return format;
}

function fractionDigits(currency: string) {
  return formatOf(currency).resolvedOptions().maximumFractionDigits ?? 2;
}

export function money(amountMinor: number, currency: string) {
  return formatOf(currency).format(amountMinor / 10 ** fractionDigits(currency));
}

export function toMinor(amount: string, currency: string) {
  return Math.round(Number(amountText(amount) ?? amount) * 10 ** fractionDigits(currency));
}

export function fromMinor(amountMinor: number, currency: string) {
  return (amountMinor / 10 ** fractionDigits(currency)).toFixed(fractionDigits(currency));
}

export function cycleLabel(rule: string) {
  return billingCycles.find(([value]) => value === rule)?.[1].toLowerCase() ?? 'custom cycle';
}

export function shortDate(text: string) {
  return formatDay(text, { day: 'numeric', month: 'short', year: 'numeric' });
}
