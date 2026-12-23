import { HocuspocusProvider, HocuspocusProviderWebsocket } from '@hocuspocus/provider';
import { ItemKind, PageRole, SpaceRole } from '@prisma/client';
import { randomUUID } from 'node:crypto';
import { afterEach, describe, expect, it } from 'vitest';
import WebSocket from 'ws';
import * as Y from 'yjs';
import { editorFormat } from '../../src/notes/editor-format';
import { integrationApp } from './harness';

class TrustedSocket extends WebSocket {
  constructor(url: string, protocols?: string | string[]) {
    super(url, protocols, { origin: 'http://localhost:4104' });
  }
}

const paragraph = (id: string, text: string) => ({ type: 'paragraph', attrs: { id }, content: [{ type: 'text', text }] });

describe('Page documents against Postgres', () => {
  const strata = integrationApp();
  const { member } = strata;
  const providers: HocuspocusProvider[] = [];

  afterEach(() => {
    for (const provider of providers.splice(0)) provider.destroy();
  });

  it('reads and changes a page by block, keeping search up to date and history short', async () => {
    const owner = await member('block-writer');
    const viewer = await member('block-viewer');
    const outsider = await member('block-outsider');
    await strata.join(owner.soloSpaceId, viewer, SpaceRole.VIEWER);
    const note = (await owner.call('POST', `/spaces/${owner.soloSpaceId}/notes`, { title: 'Blocks' })).body;
    const path = `/notes/${note.id}/document`;
    const [first, second] = [randomUUID(), randomUUID()];

    const written = await owner.call('PATCH', path, { ops: [{ op: 'insert', after: null, node: paragraph(first, 'pelican') }, { op: 'insert', after: first, node: paragraph(second, 'heron') }] });
    expect(written.status).toBe(200);
    expect(written.body.blocks).toEqual([paragraph(first, 'pelican'), paragraph(second, 'heron')]);
    expect((await viewer.call('GET', path)).body).toEqual(written.body);
    expect((await strata.prisma.searchDocument.findUniqueOrThrow({ where: { itemId: note.id } })).bodyText).toBe('pelican\nheron');

    const changed = await owner.call('PATCH', path, { ops: [{ op: 'move', id: second, after: null }, { op: 'set', id: first, node: paragraph(first, 'pelicans') }] });
    expect(changed.body.blocks).toEqual([paragraph(second, 'heron'), paragraph(first, 'pelicans')]);
    expect(changed.body.revision).not.toBe(written.body.revision);
    expect(await strata.prisma.noteVersion.count({ where: { itemId: note.id } })).toBe(1);

    const refused = await owner.call('PATCH', path, { ops: [{ op: 'delete', id: first }, { op: 'delete', id: randomUUID() }] });
    expect(refused).toMatchObject({ status: 409, body: { message: 'This page changed. Reload it and try again.' } });
    expect((await owner.call('GET', path)).body).toEqual(changed.body);

    expect((await viewer.call('PATCH', path, { ops: [{ op: 'delete', id: first }] })).status).toBe(403);
    expect((await outsider.call('GET', path)).status).toBe(404);
    expect((await owner.call('PATCH', path, { ops: [] })).status).toBe(400);
    const board = (await owner.call('POST', `/spaces/${owner.soloSpaceId}/notes`, { board: true })).body;
    expect((await owner.call('GET', `/notes/${board.id}/document`)).status).toBe(400);
    expect((await owner.call('PATCH', `/notes/${board.id}/document`, { ops: [{ op: 'delete', id: first }] })).status).toBe(400);
  });

  it('writes into the live page that an open editor is changing', async () => {
    const owner = await member('block-live');
    const note = (await owner.call('POST', `/spaces/${owner.soloSpaceId}/notes`, {})).body;
    const id = randomUUID();
    await owner.call('PATCH', `/notes/${note.id}/document`, { ops: [{ op: 'insert', after: null, node: paragraph(id, 'typed') }] });
    const document = new Y.Doc();
    const provider = new HocuspocusProvider({
      websocketProvider: new HocuspocusProviderWebsocket({ url: `${strata.base.replace('http', 'ws')}/api/v1/realtime?format=${editorFormat}`, WebSocketPolyfill: TrustedSocket }),
      name: note.id,
      document,
      token: owner.token,
    });
    provider.attach();
    providers.push(provider);
    await expect.poll(() => provider.isSynced).toBe(true);
    const shared = (document.getXmlFragment('default').get(0) as Y.XmlElement).get(0) as Y.XmlText;
    shared.insert(0, 'web ');
    await expect.poll(async () => (await owner.call('GET', `/notes/${note.id}/document`)).body.blocks).toEqual([paragraph(id, 'web typed')]);

    const patched = await owner.call('PATCH', `/notes/${note.id}/document`, { ops: [{ op: 'set', id, node: paragraph(id, 'web typed phone') }] });

    expect(patched.body.blocks).toEqual([paragraph(id, 'web typed phone')]);
    await expect.poll(() => shared.toString()).toBe('web typed phone');
  });

  it('will not let a page-only editor point the page at things they cannot open', async () => {
    const owner = await member('block-owner');
    const guest = await member('block-guest');
    const note = (await owner.call('POST', `/spaces/${owner.soloSpaceId}/notes`, {})).body;
    await strata.prisma.pageGrant.create({ data: { itemId: note.id, userId: guest.id, role: PageRole.EDIT } });
    const secret = await strata.item(owner.soloSpaceId, 'Secret', ItemKind.NOTE);

    const added = await guest.call('PATCH', `/notes/${note.id}/document`, { ops: [{ op: 'insert', after: null, node: { type: 'childPage', attrs: { id: randomUUID(), pageId: secret.id } } }] });

    expect(added.status).toBe(403);
    expect((await owner.call('GET', `/notes/${note.id}/document`)).body.blocks).toEqual([]);
  });
});
