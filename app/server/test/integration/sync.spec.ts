import { describe, expect, it } from 'vitest';
import { integrationApp } from './harness';

describe('Syncing a phone against Postgres and Redis', () => {
  const strata = integrationApp();

  it('makes one note for a repeated send and counts what changed', async () => {
    const owner = await strata.member('phone');
    const send = async () => {
      const response = await fetch(`${strata.base}/me/notes`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${owner.token}`, 'Content-Type': 'application/json', 'Idempotency-Key': 'outbox-entry-1' },
        body: JSON.stringify({ quick: true, text: 'Call mum' }),
      });
      return { status: response.status, replayed: response.headers.get('idempotent-replayed'), body: (await response.json()) as { id: string } };
    };

    const first = await send();
    const repeat = await send();

    expect(first).toMatchObject({ status: 201, replayed: null });
    expect(repeat).toEqual({ ...first, replayed: 'true' });
    expect((await owner.call('GET', '/me/notes?kind=quick')).body).toEqual([expect.objectContaining({ id: first.body.id, preview: 'Call mum' })]);
    await expect.poll(async () => (await owner.call('GET', '/me/changes/state')).body.state.items).toBeGreaterThan(0);
  });

  it('counts changes to categories and labels, which other lists show', async () => {
    const owner = await strata.member('second-phone');
    const count = async (topic: string) => ((await owner.call('GET', '/me/changes/state')).body.state[topic] as number | undefined) ?? 0;

    const spending = await count('spending');
    const { body: categories } = await owner.call('GET', '/me/spending-categories');
    expect((await owner.call('PUT', '/me/spending-categories', { categories: [...categories.map(({ name, colour }: { name: string; colour: string }) => ({ name, colour })), { name: 'pets', colour: 'teal' }] })).status).toBe(200);
    await expect.poll(() => count('spending')).toBeGreaterThan(spending);

    const items = await count('items');
    expect((await owner.call('POST', '/me/tags', { name: 'errands', color: 'blue' })).status).toBe(201);
    await expect.poll(() => count('items')).toBeGreaterThan(items);
  });
});
