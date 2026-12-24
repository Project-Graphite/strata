import { describe, expect, it } from 'vitest';
import { integrationApp, password } from './harness';

describe('Recording purchases without asking, against Postgres', () => {
  const strata = integrationApp();
  const { member } = strata;
  const start = Date.parse('2026-12-01T09:00:00Z');
  const phoneOf = (owner: Awaited<ReturnType<typeof member>>, from: string) => (minutes: number, text: string) =>
    owner.call('POST', '/me/captures', { from, text, sentStamp: String(start + minutes * 60_000) });
  const waitingOf = async (owner: Awaited<ReturnType<typeof member>>) => (await owner.call('GET', '/me/captures')).body;
  const charged = (amount: string, shop: string, card = '4321') => `Your card **${card} was charged for EGP ${amount} at ${shop}`;

  it('records a purchase at a new shop under Other and sorts it once the shop has a category', async () => {
    const owner = await member('new-shopper');
    await owner.call('POST', '/me/accounts', { name: 'CIB', currency: 'EGP', cardDigits: ['4321'] });
    const send = phoneOf(owner, 'CIB');
    const first = await send(0, charged('60.00', 'KOSHK EG'));
    expect(first.body).toEqual({ status: 'recorded', expenseId: expect.any(String) });
    expect((await owner.call('GET', `/expenses/${first.body.expenseId}`)).body).toMatchObject({ title: 'KOSHK EG', category: 'other', amountMinor: 6000 });
    expect(await waitingOf(owner)).toEqual([]);
    expect(await strata.prisma.inboxNotification.count({ where: { userId: owner.id, kind: 'capture_review' } })).toBe(0);

    await owner.call('PATCH', `/expenses/${first.body.expenseId}`, { category: 'groceries' });
    const second = await send(60, charged('30.00', 'KOSHK EG'));
    expect((await owner.call('GET', `/expenses/${second.body.expenseId}`)).body.category).toBe('groceries');

    const earlier = await send(120, charged('75.00', 'BIKE WORLD'));
    await owner.call('POST', '/me/merchant-rules', { match: 'bike world', category: 'transport' });
    expect((await owner.call('GET', `/expenses/${earlier.body.expenseId}`)).body.category).toBe('transport');
  });

  it('files money coming in as income and matches a short shop name as a whole word only', async () => {
    const owner = await member('earner');
    await owner.call('POST', '/me/accounts', { name: 'Wallet', kind: 'wallet', currency: 'EGP', senders: ['VF-Cash'], cardDigits: ['4321'] });
    const received = await phoneOf(owner, 'VF-Cash')(0, 'تم استلام مبلغ 500 جنيه من رقم 01012345678 ورصيدك الحالي 650 جنيه');
    expect((await owner.call('GET', `/expenses/${received.body.expenseId}`)).body).toMatchObject({ direction: 'received', category: 'other income' });
    await owner.call('POST', '/me/merchant-rules', { match: 'we', rename: 'WE', category: 'utilities' });
    const send = phoneOf(owner, 'CIB');
    const sweet = await send(1, charged('20.00', 'SWEET HOUSE'));
    const phone = await send(2, charged('90.00', 'WE STORE'));
    expect((await owner.call('GET', `/expenses/${sweet.body.expenseId}`)).body).toMatchObject({ title: 'SWEET HOUSE', category: 'other' });
    expect((await owner.call('GET', `/expenses/${phone.body.expenseId}`)).body).toMatchObject({ title: 'WE', category: 'utilities' });
  });

  it('asks once for a new bank account, then records the messages that were waiting for it', async () => {
    const owner = await member('new-customer');
    const send = phoneOf(owner, 'CIB');
    for (const [index, shop] of ['CARREFOUR', 'UBER', 'KOSHK EG'].entries()) expect((await send(index, charged(`${index + 1}0.00`, shop))).body.status).toBe('review');
    const bank = (await owner.call('POST', '/me/accounts', { name: 'Current', currency: 'EGP' })).body;
    const waiting = await waitingOf(owner);
    const { suggestion, id } = waiting.at(-1);
    const { title, amountMinor, merchant } = suggestion;
    const draft = { title, amountMinor, merchant, currency: 'EGP', spentOn: '2026-12-01', category: 'groceries', direction: 'spent', accountId: bank.id, cardDigits: '4321', remember: true };
    const stranger = await member('other-customer');
    const token = (await owner.call('POST', '/me/tokens', { name: 'Phone', scopes: ['spending:capture'], password })).body.token;
    expect((await stranger.call('GET', '/me/captures')).body).toEqual([]);
    expect((await stranger.call('POST', `/captures/${id}/record`, draft)).status).toBe(404);
    for (const path of [`/captures/${id}/record`, '/me/captures/record']) {
      expect((await fetch(`${strata.base}${path}`, { method: 'POST', headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }, body: JSON.stringify(draft) })).status).toBe(403);
    }
    expect((await owner.call('POST', `/captures/${id}/record`, draft)).status).toBe(201);
    expect((await owner.call('POST', `/captures/${id}/record`, draft)).status).toBe(400);
    expect(await waitingOf(owner)).toEqual([]);
    expect((await owner.call('GET', '/me/expenses')).body.expenses.map((expense: { title: string; accountId: string }) => [expense.title, expense.accountId]).sort()).toEqual([
      ['CARREFOUR', bank.id],
      ['KOSHK EG', bank.id],
      ['UBER', bank.id],
    ]);
  });

  it('learns the wording of an unfamiliar bank from one confirmed message, and asks again after a correction', async () => {
    const owner = await member('small-bank');
    const bank = (await owner.call('POST', '/me/accounts', { name: 'Tiny Bank', currency: 'EGP', senders: ['TinyBank'] })).body;
    const send = phoneOf(owner, 'TinyBank');
    const text = (amount: string, shop: string, day: string) => `Purchase of EGP ${amount} with your card ending 9911 at ${shop} on ${day} DEC 2026`;
    expect((await send(0, text('100.00', 'CARREFOUR', '01'))).body.status).toBe('review');
    const confirm = async (changes: object) => {
      const [{ id, suggestion }] = await waitingOf(owner);
      const { title, amountMinor, currency, merchant, cardDigits, direction } = suggestion;
      return owner.call('POST', `/captures/${id}/record`, { title, amountMinor, currency, merchant, cardDigits, direction, category: 'groceries', accountId: bank.id, spentOn: '2026-12-01', ...changes });
    };
    expect((await confirm({})).status).toBe(201);
    const next = await send(60, text('75.50', 'SPINNEYS', '02'));
    expect(next.body.status).toBe('recorded');
    expect((await owner.call('GET', `/expenses/${next.body.expenseId}`)).body).toMatchObject({ amountMinor: 7550, category: 'groceries', accountId: bank.id });
    expect((await send(61, 'You bought something for EGP 12.00 at SPINNEYS using card 9911')).body.status).toBe('review');

    await owner.call('PATCH', `/expenses/${next.body.expenseId}`, { direction: 'refund' });
    expect((await send(120, text('20.00', 'SPINNEYS', '03'))).body.status).toBe('review');
  });

  it('saves everything that is complete at once, exactly once, and leaves the rest', async () => {
    const owner = await member('backlog-owner');
    const viewer = await member('backlog-viewer');
    const send = phoneOf(owner, 'CIB');
    for (let index = 1; index <= 5; index++) await send(index * 30, charged(`${index}0.00`, `SHOP ${index}`));
    expect((await phoneOf(owner, 'Unknown')(200, charged('12.00', 'ELSEWHERE', '9999'))).body.status).toBe('review');
    expect((await waitingOf(owner)).length).toBe(6);
    await owner.call('POST', '/me/accounts', { name: 'CIB', currency: 'EGP', senders: ['CIB'] });

    expect((await viewer.call('POST', '/me/captures/record')).body).toEqual({ recorded: 0 });
    const answers = await Promise.all([owner.call('POST', '/me/captures/record'), owner.call('POST', '/me/captures/record')]);
    expect(answers.map((answer) => answer.body.recorded).sort()).toEqual([0, 5]);
    expect((await owner.call('GET', '/me/expenses')).body.expenses).toHaveLength(5);
    expect((await waitingOf(owner)).map((message: { sender: string }) => message.sender)).toEqual(['Unknown']);
  });

  it('saves a suggested transfer as a transfer and does not ask about that pair again', async () => {
    const owner = await member('mover');
    const bank = (await owner.call('POST', '/me/accounts', { name: 'NBE', currency: 'EGP', cardDigits: ['1234'], senders: ['BanK-AlAhly'] })).body;
    const wallet = (await owner.call('POST', '/me/accounts', { name: 'Vodafone Cash', kind: 'wallet', currency: 'EGP', senders: ['VF-Cash'] })).body;
    const topUp = (at: number, amount: number) => phoneOf(owner, 'VF-Cash')(at, `تم استلام مبلغ ${amount} جنيه من رقم 01012345678 ورصيدك الحالي ${amount + 150} جنيه`);
    const debit = (at: number, amount: number) => phoneOf(owner, 'BanK-AlAhly')(at, `تم تنفيذ تحويل لحظي بمبلغ ${amount} جم من حسابك المنتهي ب ****1234 بتاريخ 01-12-2026 11:45`);
    const received = await topUp(0, 500);
    expect((await debit(1, 500)).body.status).toBe('review');
    expect((await owner.call('POST', '/me/captures/record')).body).toEqual({ recorded: 1 });
    expect((await owner.call('GET', `/expenses/${received.body.expenseId}`)).body).toMatchObject({ direction: 'transfer', accountId: bank.id, toAccountId: wallet.id });
    const again = await topUp(60, 200);
    expect((await debit(61, 200)).body).toEqual({ status: 'recorded', expenseId: again.body.expenseId });
    expect((await owner.call('GET', '/me/spending?month=2026-12')).body).toMatchObject({ spentMinor: 0, receivedMinor: 0 });
  });
});
