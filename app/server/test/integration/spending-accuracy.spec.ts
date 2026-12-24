import { describe, expect, it } from 'vitest';
import { integrationApp } from './harness';

describe('Spending accuracy against Postgres', () => {
  const strata = integrationApp();
  const { member } = strata;
  const today = new Date().toISOString().slice(0, 10);
  const month = today.slice(0, 7);
  const rate = (currency: string, publishedOn: string, perEuro: number) =>
    strata.prisma.exchangeRate.upsert({
      where: { currency_publishedOn: { currency, publishedOn: new Date(publishedOn) } },
      create: { currency, perEuro, publishedOn: new Date(publishedOn) },
      update: { perEuro },
    });
  const balancesOf = async (owner: Awaited<ReturnType<typeof member>>) =>
    Object.fromEntries((await owner.call('GET', '/me/accounts')).body.map((account: { name: string; balanceMinor: number }) => [account.name, account.balanceMinor]));

  it('converts each transaction at the rate of its own day', async () => {
    await strata.prisma.exchangeRate.deleteMany();
    await rate('EUR', '2024-01-01', 1);
    await rate('EGP', '2024-01-10', 30);
    await rate('EGP', '2024-03-10', 50);
    await rate('EUR', '2100-01-01', 1);
    await rate('EGP', '2100-01-01', 60);
    const owner = await member('rate-watcher');
    await owner.call('PATCH', '/me', { homeCurrency: 'EGP' });
    for (const spentOn of ['2024-01-20', '2024-03-20']) await owner.call('POST', '/me/expenses', { title: 'Hotel', amountMinor: 10_000, currency: 'EUR', spentOn, category: 'travel' });

    expect((await owner.call('GET', '/me/spending?month=2024-01')).body.spentMinor).toBe(300_000);
    expect((await owner.call('GET', '/me/spending?month=2024-03')).body.spentMinor).toBe(500_000);
    expect((await owner.call('GET', '/me/expenses')).body.days).toEqual([
      expect.objectContaining({ day: '2024-03-20', spentMinor: 500_000 }),
      expect.objectContaining({ day: '2024-01-20', spentMinor: 300_000 }),
    ]);
  });

  it('filters by what an amount is worth, whatever currency it was paid in', async () => {
    const owner = await member('amount-filterer');
    await owner.call('PATCH', '/me', { homeCurrency: 'EGP' });
    for (const [title, amountMinor, currency] of [['Book', 500, 'EUR'], ['Gum', 1000, 'EGP'], ['Shoes', 100_000, 'EGP']]) {
      await owner.call('POST', '/me/expenses', { title, amountMinor, currency, spentOn: today, category: 'shopping' });
    }
    const titles = async (query: string) => (await owner.call('GET', `/me/expenses?${query}`)).body.expenses.map((expense: { title: string }) => expense.title).sort();
    expect(await titles('min=10000')).toEqual(['Book', 'Shoes']);
    expect(await titles('max=10000')).toEqual(['Gum']);
    expect(await titles('min=10000&max=50000')).toEqual(['Book']);
  });

  it('shows every screen in the same currency when no home currency is set', async () => {
    const owner = await member('dollar-earner');
    await owner.call('POST', '/me/accounts', { name: 'Dollars', currency: 'USD', balanceMinor: 100_000 });
    await owner.call('POST', '/me/expenses', { title: 'Lunch', amountMinor: 500, currency: 'USD', spentOn: today, category: 'eating out' });
    for (const path of ['/me/spending', '/me/expenses', '/me/spending/insights', '/me/net-worth']) expect((await owner.call('GET', path)).body).toMatchObject({ currency: 'USD', missing: [] });
  });

  it('leaves a purchase out of a balance that already includes it', async () => {
    const owner = await member('late-reader');
    await owner.call('POST', '/me/accounts', { name: 'CIB', currency: 'EGP', cardDigits: ['4321'], balanceMinor: 900_000 });
    const send = (at: number, text: string) => owner.call('POST', '/me/captures', { from: 'CIB', text, sentStamp: String(at) });
    const now = Date.now();
    const charged = (amount: string) => `Your card **4321 was charged for EGP ${amount} at UBER on 13/10`;

    expect((await send(now - 3 * 60 * 60_000, charged('100.00'))).body.status).toBe('recorded');
    expect(await balancesOf(owner)).toEqual({ CIB: 900_000 });
    expect((await send(now + 60_000, charged('50.00'))).body.status).toBe('recorded');
    expect(await balancesOf(owner)).toEqual({ CIB: 895_000 });
    await owner.call('POST', '/me/expenses/import', { expenses: [{ title: 'Old rent', amountMinor: 400_000, currency: 'EGP', spentOn: '2025-01-05', category: 'housing', accountId: (await owner.call('GET', '/me/accounts')).body[0].id }] });
    expect(await balancesOf(owner)).toEqual({ CIB: 895_000 });
  });

  it('keeps a balance typed today when an older bank text arrives late', async () => {
    const owner = await member('balance-typer');
    await owner.call('POST', '/me/accounts', { name: 'CIB', currency: 'EGP', cardDigits: ['4321'], balanceMinor: 900_000 });
    const text = 'تم خصم مبلغ  EGP 300.00 من بطاقة الخصم المباشر المنتهية بـ **4321 عند VODAFONE في 29/10/26 20:30 ، الرصيد المتاح 5481.53 EGP';
    expect((await owner.call('POST', '/me/captures', { from: 'CIB', text, sentStamp: String(Date.now() - 86_400_000) })).body.status).toBe('recorded');
    expect(await balancesOf(owner)).toEqual({ CIB: 900_000 });
  });

  it('counts a purchase once when it was typed by hand before the bank text came', async () => {
    const owner = await member('hand-typer');
    const bank = (await owner.call('POST', '/me/accounts', { name: 'CIB', currency: 'EGP', cardDigits: ['4321'] })).body;
    const typed = (await owner.call('POST', '/me/expenses', { title: 'Dinner with Sara', amountMinor: 45_000, currency: 'EGP', spentOn: today, category: 'gifts' })).body;
    await owner.call('POST', '/me/expenses', { title: 'Cash tip', amountMinor: 45_000, currency: 'EGP', spentOn: today, category: 'other', paymentLabel: 'Cash' });
    const text = 'Your card **4321 was charged for EGP 450.00 at MORI SUSHI';
    expect((await owner.call('POST', '/me/captures', { from: 'CIB', text, sentStamp: String(Date.now()) })).body).toEqual({ status: 'recorded', expenseId: typed.id });
    expect((await owner.call('GET', `/expenses/${typed.id}`)).body).toMatchObject({ title: 'Dinner with Sara', category: 'gifts', accountId: bank.id, cardDigits: '4321', merchant: 'MORI SUSHI' });
    expect((await owner.call('POST', '/me/captures', { from: 'CIB', text: `${text}.`, sentStamp: String(Date.now() + 1000) })).body.expenseId).not.toBe(typed.id);
    expect((await owner.call('GET', '/me/spending')).body.spentMinor).toBe(135_000);
  });

  it('leaves archived accounts out of net worth, takes refunds off a shop and hides safe to spend without budgets', async () => {
    const owner = await member('tidy-saver');
    await owner.call('PATCH', '/me', { homeCurrency: 'EGP' });
    const old = (await owner.call('POST', '/me/accounts', { name: 'Closed', currency: 'EGP', balanceMinor: 700_000 })).body;
    await owner.call('POST', '/me/accounts', { name: 'Open', currency: 'EGP', balanceMinor: 200_000 });
    await owner.call('PATCH', `/accounts/${old.id}`, { archived: true });
    expect((await owner.call('GET', '/me/net-worth')).body).toMatchObject({ accountsMinor: 200_000, totalMinor: 200_000 });

    const zara = { title: 'Zara', merchant: 'ZARA', currency: 'EGP', spentOn: today, category: 'shopping' };
    await owner.call('POST', '/me/expenses', { ...zara, amountMinor: 200_000 });
    await owner.call('POST', '/me/expenses', { ...zara, amountMinor: 150_000, direction: 'refund' });
    expect((await owner.call('GET', '/me/spending/insights')).body.merchants).toEqual([expect.objectContaining({ merchant: 'ZARA', count: 1, totalMinor: 50_000, averageMinor: 50_000 })]);

    await owner.call('PUT', '/me/budgets/shopping', { amountMinor: 1_000_000, currency: 'EGP' });
    expect((await owner.call('GET', '/me/spending')).body.safeDailyMinor).toBeGreaterThan(0);
    await owner.call('PATCH', '/me', { budgetsEnabled: false });
    expect((await owner.call('GET', '/me/spending')).body.safeDailyMinor).toBeNull();
  });

  it('counts an instalment due this month as still to pay until a text says it was paid', async () => {
    const owner = await member('phone-buyer');
    await owner.call('PATCH', '/me', { homeCurrency: 'EGP' });
    await owner.call('POST', '/me/accounts', { name: 'valU', kind: 'wallet', currency: 'EGP', senders: ['valU'] });
    const plan = (await owner.call('POST', '/me/installments', { name: 'Phone', currency: 'EGP', monthlyMinor: 100_000, count: 6, firstDueOn: `${month}-15` })).body;
    expect((await owner.call('GET', '/me/spending')).body).toMatchObject({ committedMinor: 100_000, upcomingMinor: 100_000 });
    const paid = await owner.call('POST', '/me/captures', { from: 'valU', text: 'Your installment of EGP 1,000.00 has been paid', sentStamp: String(Date.parse(`${month}-14T09:00:00Z`)) });
    expect(paid.body.status).toBe('recorded');
    expect((await owner.call('GET', '/me/installments')).body).toEqual([expect.objectContaining({ id: plan.id, paidCount: 1 })]);
    expect((await owner.call('GET', '/me/spending')).body).toMatchObject({ spentMinor: 100_000, committedMinor: 0, upcomingMinor: 0 });
  });
});
