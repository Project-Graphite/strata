import { describe, expect, it } from 'vitest';
import { integrationApp, password } from './harness';

const id = expect.any(String);
const text = expect.any(String);
const day = '2027-03-01';
const instant = expect.stringMatching(/^\d{4}-\d{2}-\d{2}T/);

describe('The stable API Lattice and Slate call', () => {
  const strata = integrationApp();
  const { member } = strata;

  async function tokenHolder(name: string, scopes = ['spaces:read', 'items:read', 'items:write']) {
    const owner = await member(name);
    const created = await owner.call('POST', '/me/tokens', { name: 'Stable API', scopes, password });
    const token: string = created.body.token;
    const call = async (method: string, path: string, body?: unknown) => {
      const response = await fetch(`${strata.base}${path}`, {
        method,
        headers: { Authorization: `Bearer ${token}`, ...(body === undefined ? {} : { 'Content-Type': 'application/json' }) },
        ...(body === undefined ? {} : { body: JSON.stringify(body) }),
      });
      const answer = await response.text();
      return { status: response.status, body: answer ? JSON.parse(answer) : null };
    };
    const ok = async (method: string, path: string, body?: unknown) => {
      const reply = await call(method, path, body);
      expect(reply.status, `${method} ${path} ${JSON.stringify(reply.body)}`).toBeLessThan(300);
      return reply.body;
    };
    return { owner, token, call, ok };
  }

  it('answers errors with a message, signs out a bad token and tells a read-only token apart', async () => {
    const writer = await tokenHolder('stable-writer');
    const reader = await tokenHolder('stable-reader', ['items:read']);
    const nobody = '/tasks/00000000-0000-0000-0000-000000000000';

    expect(writer.token).toMatch(/^strata_pat_/);
    expect((await reader.call('PATCH', nobody, {})).status).toBe(403);
    expect([401, 403]).not.toContain((await writer.call('PATCH', nobody, {})).status);

    const invalid = await writer.call('POST', '/me/tasks', {});
    expect(invalid.status).toBe(400);
    expect([invalid.body.message].flat()[0]).toEqual(text);

    const signedOut = await fetch(`${strata.base}/tasks/today`, { headers: { Authorization: 'Bearer strata_pat_unknown' } });
    expect(signedOut.status).toBe(401);
    expect(await signedOut.json()).toMatchObject({ message: text });
  });

  it('keeps the shape of pages, spaces and search', async () => {
    const { owner, ok } = await tokenHolder('stable-pages');

    const made = await ok('POST', '/me/notes', { title: 'Stable quick note', text: 'first line', quick: true });
    const note = { id, slug: text, title: 'Stable quick note', quick: true, pinnedAt: null, updatedAt: instant };
    expect(made).toMatchObject(note);
    expect(await ok('GET', '/me/notes?kind=quick')).toContainEqual(expect.objectContaining(note));
    expect(await ok('GET', `/notes/${made.id}`)).toMatchObject({ ...note, trashedAt: null });

    await ok('PUT', `/notes/${made.id}/content`, { text: 'second line' });
    expect(await ok('GET', `/notes/${made.id}/content`)).toMatchObject({ text: 'second line' });
    await ok('PATCH', `/notes/${made.id}`, { title: 'Renamed note', expectedTitle: 'Stable quick note' });
    expect((await ok('GET', `/notes/${made.id}`)).title).toBe('Renamed note');

    const spaces = await ok('GET', '/spaces');
    expect(spaces).toContainEqual(expect.objectContaining({ id: owner.soloSpaceId, name: text, archived: false }));

    await owner.call('POST', `/spaces/${owner.soloSpaceId}/notes`, { title: 'Findable parent' });
    await ok('POST', '/me/notes', { title: 'Personal page' });
    const page = { id, title: text, kind: text, quick: expect.any(Boolean), hasChildren: expect.any(Boolean) };
    const mine = await ok('GET', '/me/page-children');
    expect(mine).toHaveProperty('nextCursor');
    expect(mine.pages[0]).toMatchObject(page);
    const spaced = await ok('GET', `/spaces/${owner.soloSpaceId}/page-children`);
    expect(spaced).toHaveProperty('nextCursor');
    expect(spaced.pages[0]).toMatchObject(page);
    expect((await ok('GET', `/me/page-children?parentId=${mine.pages[0].id}`)).pages).toEqual([]);
    expect((await ok('GET', `/spaces/${owner.soloSpaceId}/page-children?parentId=${spaced.pages[0].id}`)).pages).toEqual([]);

    const found = await ok('GET', '/search?q=Findable');
    expect(found.items[0]).toMatchObject({ id, title: 'Findable parent', kind: 'note', slug: text });

    await ok('POST', `/items/${made.id}/trash`);
    expect(await ok('GET', `/items/${made.id}`)).toMatchObject({ title: 'Renamed note', trashedAt: instant });
  });

  it('keeps the look of a page whose text comes back changed', async () => {
    const { ok } = await tokenHolder('stable-look');
    const note = (await ok('POST', '/me/notes', { title: 'Shopping', quick: true })).id;
    await ok('PUT', `/notes/${note}/content`, { blocks: [['heading', 'Shop'], ['tasks', ['Milk', 'Tea']]] });
    const { text: before } = await ok('GET', `/notes/${note}/content`);

    await ok('PUT', `/notes/${note}/content`, { text: before.replace('Tea', 'Green tea\nBread') });

    expect(await ok('GET', `/notes/${note}/content`)).toEqual({ text: 'Shop\nMilk\nGreen tea\nBread' });
    const task = (words: string) => ({ type: 'taskItem', content: [{ type: 'paragraph', content: [{ type: 'text', text: words }] }] });
    expect((await ok('GET', `/notes/${note}/document`)).blocks).toMatchObject([
      { type: 'heading', content: [{ type: 'text', text: 'Shop' }] },
      { type: 'taskList', content: ['Milk', 'Green tea', 'Bread'].map(task) },
    ]);
  });

  it('keeps the shape of tasks', async () => {
    const { ok } = await tokenHolder('stable-tasks');

    const made = await ok('POST', '/me/tasks', { title: 'Stable task', dueDate: day, dueTime: '09:30' });
    expect(made).toMatchObject({ id });
    const task = { id: made.id, title: 'Stable task', dueDate: day, completedAt: null };
    expect(await ok('GET', `/tasks/${made.id}`)).toMatchObject({ ...task, dueTime: '09:30', status: text });

    const listed = await ok('GET', '/me/tasks?page=1');
    expect(listed).toMatchObject({ totalPages: 1 });
    expect(listed.results).toContainEqual(expect.objectContaining(task));

    await ok('PATCH', `/tasks/${made.id}`, { dueDate: null });
    await ok('PATCH', `/tasks/${made.id}`, { dueDate: new Date().toISOString().slice(0, 10), dueTime: null });
    expect(await ok('GET', '/tasks/today')).toContainEqual(expect.objectContaining({ id: made.id, title: 'Stable task', dueDate: text, completedAt: null }));
    await ok('PATCH', `/tasks/${made.id}`, { title: 'Renamed task' });

    await ok('POST', `/tasks/${made.id}/complete`);
    expect(await ok('GET', `/tasks/${made.id}`)).toMatchObject({ title: 'Renamed task', status: 'done', completedAt: instant });
    await ok('POST', `/tasks/${made.id}/reopen`);
    expect((await ok('GET', `/tasks/${made.id}`)).status).not.toBe('done');
  });

  it('keeps the shape of events, guests and the agenda', async () => {
    const { owner, ok } = await tokenHolder('stable-events');
    const followed = await strata.prisma.calendarSubscription.create({
      data: { userId: owner.id, name: 'Team', urlSealed: 'sealed', host: 'calendar.example.com', lastFetchedAt: new Date() },
    });
    await strata.prisma.subscribedEvent.create({
      data: { subscriptionId: followed.id, uid: 'stable-uid', title: 'Followed', startsOn: new Date(day), startTime: '11:00', endsOn: new Date(day), endTime: '12:00', timeZone: 'Etc/UTC' },
    });
    const body = {
      title: 'Stable event',
      startsOn: day,
      startTime: '10:00',
      endsOn: day,
      endTime: '11:00',
      timeZone: 'Etc/UTC',
      location: 'Room',
      meetingUrl: 'https://meet.example.com/room',
      description: 'About',
      repeatRule: null,
    };

    const made = await ok('POST', '/me/events', body);
    expect(made).toMatchObject({ id });
    await ok('PATCH', `/events/${made.id}`, { title: 'Stable event', location: 'Hall' });
    await ok('POST', '/me/tasks', { title: 'Due that day', dueDate: day });

    const invited = await ok('POST', `/events/${made.id}/guests`, { name: 'Guest', email: strata.email('guest') });
    expect(invited).toMatchObject({ guest: { id }, emailed: expect.any(Boolean) });
    expect(await ok('GET', `/events/${made.id}`)).toMatchObject({
      ...body,
      location: 'Hall',
      guests: [{ id: invited.guest.id, name: 'Guest', response: 'pending' }],
    });

    const agenda = await ok('GET', `/agenda?from=${day}&to=2027-03-02`);
    const entry = (kind: string) => agenda.find((found: { kind: string }) => found.kind === kind);
    expect(entry('event')).toMatchObject({ itemId: made.id, title: 'Stable event', allDay: false, start: instant, end: instant, location: 'Hall' });
    expect(entry('task')).toMatchObject({ itemId: id, title: 'Due that day', allDay: true, start: day, end: null, location: null });
    expect(entry('external')).toMatchObject({ title: 'Followed', allDay: false, start: instant, end: instant, calendarId: followed.id, uid: 'stable-uid' });

    expect(await ok('GET', '/me/calendars')).toContainEqual(expect.objectContaining({ id: followed.id, name: 'Team', lastError: null }));
    await ok('POST', '/me/calendars/refresh');
    expect(await ok('GET', `/calendars/${followed.id}/event?uid=stable-uid`)).toMatchObject({ title: 'Followed', startsOn: day, startTime: '11:00', endsOn: day, endTime: '12:00', timeZone: 'Etc/UTC' });

    await ok('DELETE', `/events/${made.id}/guests/${invited.guest.id}`);
    expect((await ok('GET', `/events/${made.id}`)).guests).toEqual([]);
  });

  it('keeps the shape of Google calendars', async () => {
    const { owner, ok } = await tokenHolder('stable-google');
    const calendar = await strata.prisma.googleCalendar.create({ data: { userId: owner.id, calendarId: 'primary', name: 'Work', color: '#112233' } });
    const listed = { id: calendar.id, name: 'Work', color: '#112233', synced: true, writable: true };

    expect((await ok('GET', '/me/google/calendars')).calendars).toContainEqual(expect.objectContaining({ ...listed, isDefault: false }));
    await ok('POST', `/me/google/calendars/${calendar.id}/default`);
    expect((await ok('GET', '/me/google/calendars')).calendars).toContainEqual(expect.objectContaining({ ...listed, isDefault: true }));
  });

  it('keeps the bank message choice apart from the profile', async () => {
    const owner = await member('stable-banks');

    expect((await owner.call('GET', '/me/bank-regions')).body).toEqual({ regions: ['EG'], available: ['EG'] });
    expect((await owner.call('PUT', '/me/bank-regions', { regions: [] })).body).toEqual({ regions: [], available: ['EG'] });
    expect((await owner.call('POST', '/me/captures', { from: 'CIB', text: 'Payment of EGP 5.00 has been received for your credit card ending with 1234' })).status).toBe(200);
    expect((await owner.call('PUT', '/me/bank-regions', { regions: ['XX'] })).status).toBe(400);
    expect((await owner.call('GET', '/me')).body).not.toHaveProperty('mutedBankRegions');
  });

  it('keeps the shape of habits', async () => {
    const { ok } = await tokenHolder('stable-habits');

    const made = await ok('POST', '/me/habits', { name: 'Stretch', perWeek: 3 });
    expect(made).toMatchObject({ id });
    await ok('PATCH', `/habits/${made.id}`, { name: 'Stretch more', perWeek: 4 });
    const today = new Date().toISOString().slice(0, 10);
    await ok('PUT', `/habits/${made.id}/check-ins/${today}`);
    expect(await ok('GET', '/me/habits')).toContainEqual(expect.objectContaining({ id: made.id, name: 'Stretch more', perWeek: 4, recent: expect.arrayContaining([today]) }));
    await ok('DELETE', `/habits/${made.id}/check-ins/${today}`);
    await ok('DELETE', `/habits/${made.id}`);
  });
});
