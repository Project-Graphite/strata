import { ForbiddenException, Injectable, Logger, OnApplicationBootstrap, OnModuleDestroy, PayloadTooLargeException } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { HttpAdapterHost } from '@nestjs/core';
import { JwtService } from '@nestjs/jwt';
import { LinkKind, ShareAccess, SpaceRole } from '@prisma/client';
import { Hocuspocus, type Connection, type Document } from '@hocuspocus/server';
import type { IncomingMessage, Server } from 'node:http';
import type { Duplex } from 'node:stream';
import { WebSocketServer } from 'ws';
import { messageYjsSyncStep1 } from 'y-protocols/sync';
import * as Y from 'yjs';
import { AccessService, audienceOf, homeOf } from '../access/access.service';
import { refreshReuseGraceMs } from '../auth/auth.service';
import { JwtStrategy, type AccessTokenPayload } from '../auth/jwt.strategy';
import { ChangesService } from '../changes/changes.service';
import { liveShareLink, unexpiredLink } from '../share-links/live-share-link';
import { boardElementsKey, documentLinks, documentText, pageKinds, updateLinks } from '../notes/document-text';
import { fillBlockIds } from '../notes/block-ids';
import { boardThumbnail } from '../notes/board-thumbnail';
import { maxDocumentBytes } from '../notes/document-limits';
import { editorFormat } from '../notes/editor-format';
import { PageAccessService } from '../notes/page-access.service';
export { editorFormat } from '../notes/editor-format';
import { PrismaService } from '../prisma/prisma.service';
import { watchedLink, WatchersService } from '../watchers/watchers.service';

const realtimePath = '/api/v1/realtime';
const maxUpdateBytes = maxDocumentBytes + 256 * 1024;
const maxDocumentsPerUser = 40;
const maxGuestsPerLink = 100;
const recheckMs = 60_000;
const versionEveryMs = 15 * 60 * 1000;
const maxLinksPerNote = 200;
const editingMs = 5_000;
const removedMs = 60 * 60 * 1000;
const awayMs = 30 * 60 * 1000;
const viewerKeyPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

interface BoardVersion {
  version?: number;
  isDeleted?: boolean;
}

export const guestTokenPrefix = 'share:';

export type RealtimeContext =
  | { userId: string; role: SpaceRole; signedInAt?: Date; name?: string; restrictedReferences?: boolean; managesSharing?: boolean; incremental?: boolean }
  | { userId: null; shareLinkId: string; presenceId: string; name: string };

function openerOf(context: RealtimeContext) {
  return context.userId === null ? `link/${context.shareLinkId}` : context.userId;
}

function presenceIdOf(context: RealtimeContext) {
  return context.userId === null ? context.presenceId : `member/${context.userId}`;
}

function candidateLinks(document: Y.Doc, update: Uint8Array) {
  const candidate = new Y.Doc();
  try {
    Y.applyUpdate(candidate, Y.encodeStateAsUpdate(document));
    Y.applyUpdate(candidate, update);
    return documentLinks(candidate);
  } finally {
    candidate.destroy();
  }
}

function sessionKey({ userId, signedInAt }: { userId: string; signedInAt?: Date | null }) {
  return `${userId}/${signedInAt?.toISOString()}`;
}

function rejectUpgrade(socket: Duplex, status: number, reason: string) {
  socket.end(`HTTP/1.1 ${status} ${reason}\r\nConnection: close\r\nContent-Length: 0\r\n\r\n`);
}

@Injectable()
export class RealtimeService implements OnApplicationBootstrap, OnModuleDestroy {
  private readonly logger = new Logger(RealtimeService.name);
  private readonly sockets = new WebSocketServer({ noServer: true, maxPayload: maxUpdateBytes });
  private readonly openDocuments = new Map<string, Set<string>>();
  private readonly savedSnapshots = new Map<string, Y.Snapshot>();
  private readonly lastEditors = new Map<string, RealtimeContext>();
  private readonly activity = new Map<Connection<RealtimeContext>, { activeAt: number; presentAt: number; editedAt: number; idle: boolean }>();
  private readonly presencePayloads = new Map<string, string>();
  private readonly removed = new Map<string, number>();
  private readonly editors = new Map<string, Set<string>>();
  private closing = false;
  private pendingShutdown?: Promise<void>;
  private readonly trustedOrigins: string[];
  private readonly accessTokenSecret: string;
  private recheck?: NodeJS.Timeout;
  private presenceTimer?: NodeJS.Timeout;
  readonly hocuspocus: Hocuspocus<RealtimeContext>;

  constructor(
    private readonly adapterHost: HttpAdapterHost,
    private readonly prisma: PrismaService,
    private readonly access: AccessService,
    private readonly jwt: JwtService,
    private readonly sessions: JwtStrategy,
    private readonly changes: ChangesService,
    config: ConfigService,
    private readonly pages: PageAccessService,
    private readonly watchers: WatchersService,
  ) {
    this.trustedOrigins = config.get<string>('AUTH_TRUSTED_ORIGINS')?.split(',') ?? [];
    this.accessTokenSecret = config.getOrThrow<string>('AUTH_ACCESS_TOKEN_SECRET');
    this.hocuspocus = new Hocuspocus<RealtimeContext>({
      quiet: true,
      debounce: 2_000,
      maxDebounce: 10_000,
      flushDelay: 16,
      onAuthenticate: async ({ connectionConfig, documentName, requestParameters, socketId, token }) => {
        if (Number(requestParameters.get('format')) < editorFormat) throw Object.assign(new Error('outdated'), { reason: 'outdated' });
        const { context, readOnly } = token.startsWith(guestTokenPrefix)
          ? await this.guest(token.slice(guestTokenPrefix.length), documentName, requestParameters.get('viewer'), socketId)
          : await this.member(token, documentName);
        if ((this.removed.get(`${documentName} ${presenceIdOf(context)}`) ?? 0) > Date.now()) throw Object.assign(new Error('removed'), { reason: 'removed' });
        const opener = openerOf(context);
        const open = this.openDocuments.get(opener) ?? new Set<string>();
        const key = `${socketId}/${documentName}`;
        if (!open.has(key) && open.size >= (context.userId ? maxDocumentsPerUser : maxGuestsPerLink)) throw new Error('Too many open documents');
        open.add(key);
        this.openDocuments.set(opener, open);
        connectionConfig.readOnly = readOnly;
        return context;
      },
      onLoadDocument: async ({ document, documentName }) => {
        const stored = await this.prisma.noteDocument.findUnique({ where: { itemId: documentName }, select: { state: true } });
        if (stored) Y.applyUpdate(document, new Uint8Array(stored.state));
        fillBlockIds(document.getXmlFragment('default'), documentName);
        this.savedSnapshots.set(documentName, Y.snapshot(document));
        return document;
      },
      connected: async ({ connection }) => {
        this.activity.set(connection, { activeAt: Date.now(), presentAt: Date.now(), editedAt: 0, idle: false });
        this.sendPresence(connection.document);
        this.sendSaved(connection.document);
        await this.sendTitle(connection);
      },
      onStateless: async ({ connection, payload }) => {
        if (payload === 'active' || payload === 'idle') {
          const activity = this.activity.get(connection);
          if (activity) {
            activity.activeAt = Date.now();
            if (payload === 'active') activity.presentAt = Date.now();
            activity.idle = payload === 'idle';
            this.sendPresence(connection.document, true);
          }
          return;
        }
        if (payload.startsWith('{')) {
          const { type, id } = JSON.parse(payload) as { type?: unknown; id?: unknown };
          const context = connection.context as RealtimeContext;
          if (type === 'remove' && typeof id === 'string' && context.userId !== null && context.managesSharing) this.removeViewer(connection.document, id);
          return;
        }
        if (payload === 'retry-save' && !connection.readOnly) {
          await this.saveNow(connection.document);
          return;
        }
        if (payload !== 'status') return;
        this.sendPresence(connection.document);
        this.sendSaved(connection.document);
        await this.sendTitle(connection);
      },
      beforeSync: async ({ connection, context, document, payload, type }) => {
        if (connection.readOnly || type === messageYjsSyncStep1 || (context.userId !== null && !context.restrictedReferences)) return;
        const next = updateLinks(document, payload) ?? candidateLinks(document, payload);
        if (next.files.size === 0 && next.mentions.size === 0) return;
        const refused = await this.refusedReference(context.userId, documentLinks(document), next);
        if (refused) throw Object.assign(new Error(`Edits cannot add inaccessible ${refused}`), { code: 4403, reason: 'Edit rejected' });
      },
      beforeHandleAwareness: async ({ connection, context, document, states }) => {
        if (!connection || !context) return;
        for (const [clientId, state] of states) {
          if (Object.keys(state).length === 0 || [...document.connections].some(([other, entry]) => other !== connection && entry.clients.has(clientId))) states.delete(clientId);
        }
        if (states.size > 1) throw new Error('Send only your own presence');
        for (const state of states.values()) {
          if (JSON.stringify(state).length > 4096) throw new Error('Presence is too large');
          state.user = { id: presenceIdOf(context), name: context.name, color: /^#[0-9a-f]{6}$/i.test(state.user?.color) ? state.user.color : '#6a9eea' };
        }
      },
      afterUnloadDocument: async ({ documentName }) => {
        if (!this.closing) {
          this.savedSnapshots.delete(documentName);
          this.lastEditors.delete(documentName);
          this.presencePayloads.delete(documentName);
        }
      },
      onChange: async ({ document, documentName, context, connection }) => {
        if (context) this.lastEditors.set(documentName, context);
        if (context?.userId && connection && !connection.readOnly) this.editors.set(documentName, (this.editors.get(documentName) ?? new Set()).add(context.userId));
        const activity = connection && this.activity.get(connection);
        if (activity && !connection.readOnly) {
          const wasEditing = !activity.idle && Date.now() - activity.editedAt < editingMs;
          activity.activeAt = Date.now();
          activity.presentAt = Date.now();
          activity.editedAt = Date.now();
          activity.idle = false;
          if (!wasEditing) this.sendPresence(document, true);
        }
      },
      onStoreDocument: async ({ clientsCount, document, documentName, lastContext }) => {
        const state = Y.encodeStateAsUpdate(document);
        const snapshot = Y.snapshot(document);
        const thumbnail = document.getMap(boardElementsKey).size > 0 ? boardThumbnail(document) : undefined;
        if (state.byteLength > maxDocumentBytes) {
          this.logger.warn(`Note ${documentName} is over the size limit and was not saved`);
          document.broadcastStateless(JSON.stringify({ type: 'too-large' }));
          for (const connection of document.getConnections()) connection.close({ code: 4413, reason: 'This page is too large' });
          return;
        }
        const [, , item] = await this.prisma.$transaction([
          this.prisma.noteDocument.upsert({
            where: { itemId: documentName },
            create: { itemId: documentName, state: Buffer.from(state), thumbnail },
            update: { state: Buffer.from(state), thumbnail },
          }),
          this.prisma.searchDocument.updateMany({ where: { itemId: documentName }, data: { bodyText: documentText(document), updatedAt: new Date() } }),
          this.prisma.item.update({
            where: { id: documentName },
            data: { updatedById: lastContext?.userId ?? null, updatedAt: new Date() },
          }),
        ]).catch((error: unknown) => {
          document.broadcastStateless(JSON.stringify({ type: 'save-failed' }));
          throw error;
        });
        this.savedSnapshots.set(documentName, snapshot);
        this.sendSaved(document);
        this.changes.notify('pages', audienceOf(homeOf(item)));
        if (lastContext?.userId) await this.syncLinks(documentName, document, lastContext.userId);
        await this.snapshot(documentName, state, lastContext?.userId ?? null, clientsCount === 0 && !(lastContext?.userId && lastContext.incremental));
      },
      onDisconnect: async ({ clientsCount, context, document, documentName, socketId }) => {
        if (!context) return;
        for (const connection of this.activity.keys()) if (connection.socketId === socketId && connection.document === document) this.activity.delete(connection);
        this.sendPresence(document);
        const opener = openerOf(context);
        const open = this.openDocuments.get(opener);
        open?.delete(`${socketId}/${documentName}`);
        if (open?.size === 0) this.openDocuments.delete(opener);
        if (clientsCount === 0) {
          await this.snapshot(documentName, Y.encodeStateAsUpdate(document), this.lastEditors.get(documentName)?.userId ?? null, !(context.userId && context.incremental)).catch((error: unknown) => {
            this.logger.error(`Could not save the final history snapshot for page ${documentName}`, error);
          });
          const editors = this.editors.get(documentName);
          this.editors.delete(documentName);
          if (editors) {
            await this.reportEdits(documentName, [...editors]).catch((error: unknown) => {
              this.logger.error(`Could not tell watchers about edits to page ${documentName}`, error);
            });
          }
        }
      },
    });
  }

  private sendPresence(document: Document, changedOnly = false) {
    const people = new Map<string, { id: string; name: string; access: 'view' | 'edit'; guest: boolean; link: boolean; manages: boolean; activity: 'reading' | 'editing' | 'idle' }>();
    for (const connection of document.getConnections()) {
      const context = connection.context as RealtimeContext;
      const id = presenceIdOf(context);
      const activity = this.activity.get(connection);
      const state = !activity || activity.idle || Date.now() - activity.activeAt > 45_000 ? 'idle' : !connection.readOnly && Date.now() - activity.editedAt < editingMs ? 'editing' : 'reading';
      const previous = people.get(id);
      people.set(id, {
        id, name: context.name ?? 'Member',
        access: !connection.readOnly || previous?.access === 'edit' ? 'edit' : 'view', guest: id.startsWith('guest/'),
        link: context.userId === null && (previous?.link ?? true),
        manages: (context.userId !== null && Boolean(context.managesSharing)) || Boolean(previous?.manages),
        activity: previous?.activity === 'editing' || state === 'editing' ? 'editing' : previous?.activity === 'reading' || state === 'reading' ? 'reading' : 'idle',
      });
    }
    const payload = JSON.stringify({ type: 'presence', people: [...people.values()] });
    if (!changedOnly || this.presencePayloads.get(document.name) !== payload) document.broadcastStateless(payload);
    this.presencePayloads.set(document.name, payload);
  }

  private sendSaved(document: Document) {
    const snapshot = this.savedSnapshots.get(document.name);
    if (snapshot) document.broadcastStateless(JSON.stringify({ type: 'saved', snapshot: Buffer.from(Y.encodeSnapshot(snapshot)).toString('base64') }));
  }

  titleChanged(itemId: string, title: string, updatedAt: Date) {
    this.hocuspocus.documents.get(itemId)?.broadcastStateless(JSON.stringify({ type: 'title', title, updatedAt }));
  }

  private async sendTitle(connection: Connection<RealtimeContext>) {
    const item = await this.prisma.item.findUnique({ where: { id: connection.document.name }, select: { title: true, updatedAt: true } });
    if (item) connection.sendStateless(JSON.stringify({ type: 'title', title: item.title, updatedAt: item.updatedAt }));
  }

  onApplicationBootstrap() {
    const server = this.adapterHost.httpAdapter.getHttpServer() as Server;
    server.on('upgrade', (request: IncomingMessage, socket: Duplex, head: Buffer) => this.upgrade(request, socket, head));
    this.recheck = setInterval(() => void this.recheckAccess().catch((error: unknown) => this.logger.error('Could not recheck live page access', error)), recheckMs);
    this.recheck.unref();
    this.presenceTimer = setInterval(() => this.sweepPresence(), 5_000);
    this.presenceTimer.unref();
  }

  sweepPresence() {
    const now = Date.now();
    for (const [key, until] of this.removed) if (until <= now) this.removed.delete(key);
    for (const [connection, activity] of this.activity) if (connection.context.userId === null && now - activity.presentAt > awayMs) connection.close({ code: 4408, reason: 'Inactive' });
    for (const document of this.hocuspocus.documents.values()) this.sendPresence(document, true);
  }

  onModuleDestroy() {
    this.pendingShutdown ??= this.drain();
    return this.pendingShutdown;
  }

  private async saveNow(document: Document) {
    const saved = this.savedSnapshots.get(document.name);
    if (saved && Y.equalSnapshots(saved, Y.snapshot(document)) && !this.hocuspocus.debouncer.isDebounced(`onStoreDocument-${document.name}`) && !this.hocuspocus.debouncer.isCurrentlyExecuting(`onStoreDocument-${document.name}`)) {
      this.sendSaved(document);
      return;
    }
    await this.hocuspocus.storeDocumentHooks(document, {
      instance: this.hocuspocus,
      document,
      documentName: document.name,
      clientsCount: document.getConnectionsCount(),
      lastContext: this.lastEditors.get(document.name),
      lastTransactionOrigin: undefined,
    }, true);
  }

  private async drain() {
    this.closing = true;
    clearInterval(this.recheck);
    clearInterval(this.presenceTimer);
    for (const client of this.sockets.clients) client.pause();
    const documents = [...this.hocuspocus.documents.values()];
    try {
      await Promise.all(documents.flatMap((document) => document.getConnections().map((connection) => connection.waitForPendingMessages())));
      this.hocuspocus.closeConnections();
      await Promise.all(documents.filter((document) => !document.isDestroyed).map((document) => this.saveNow(document)));
      for (const document of documents) {
        if (document.isDestroyed || Y.encodeStateAsUpdate(document).byteLength > maxDocumentBytes) continue;
        const saved = this.savedSnapshots.get(document.name);
        if (!saved || !Y.equalSnapshots(saved, Y.snapshot(document))) throw new Error(`Page ${document.name} could not be saved before shutdown`);
      }
    } finally {
      for (const client of this.sockets.clients) client.terminate();
      await new Promise<void>((resolve) => this.sockets.close(() => resolve()));
      this.savedSnapshots.clear();
      this.lastEditors.clear();
      this.activity.clear();
      this.presencePayloads.clear();
    }
  }

  async syncLinks(noteId: string, document: Y.Doc, userId: string) {
    const { files, mentions } = documentLinks(document);
    for (const [kind, wanted] of [
      [LinkKind.MENTION, mentions],
      [LinkKind.ATTACHMENT, files],
    ] as const) {
      wanted.delete(noteId);
      const existing = await this.prisma.itemLink.findMany({ where: { sourceItemId: noteId, kind }, select: { id: true, targetItemId: true } });
      const stale = existing.filter((link) => !wanted.has(link.targetItemId)).map((link) => link.id);
      if (stale.length) await this.prisma.itemLink.deleteMany({ where: { id: { in: stale } } });
      const known = new Set(existing.map((link) => link.targetItemId));
      for (const targetItemId of [...wanted].filter((id) => !known.has(id)).slice(0, maxLinksPerNote)) {
        const readable = await this.prisma.item.findFirst({ where: { id: targetItemId, OR: [this.access.itemsOf(userId), this.pages.pagesOf(userId)] }, select: { id: true } });
        if (readable) {
          await this.prisma.itemLink.createMany({ data: [{ sourceItemId: noteId, targetItemId, kind, createdById: userId }], skipDuplicates: true });
        }
      }
    }
  }

  async snapshot(itemId: string, state: Uint8Array, userId: string | null, sessionEnded: boolean) {
    if (state.byteLength > maxDocumentBytes) return;
    const latest = await this.prisma.noteVersion.findFirst({
      where: { itemId },
      orderBy: { createdAt: 'desc' },
      select: { createdAt: true, state: true },
    });
    if (latest && Buffer.compare(Buffer.from(latest.state), Buffer.from(state)) === 0) return;
    if (latest && !sessionEnded && Date.now() - latest.createdAt.getTime() < versionEveryMs) return;
    const empty = Y.encodeStateAsUpdate(new Y.Doc());
    if (!latest && Buffer.compare(Buffer.from(empty), Buffer.from(state)) === 0) return;
    await this.prisma.noteVersion.create({ data: { itemId, state: Buffer.from(state), createdById: userId } });
  }

  async restore(itemId: string, versionState: Uint8Array, context: RealtimeContext) {
    const direct = await this.hocuspocus.openDirectConnection(itemId, context);
    try {
      await this.snapshot(itemId, Y.encodeStateAsUpdate(direct.document!), context.userId, true);
      await direct.transact((document) => {
        const snapshot = new Y.Doc();
        Y.applyUpdate(snapshot, versionState);
        const target = document.getXmlFragment('default');
        target.delete(0, target.length);
        target.insert(
          0,
          snapshot
            .getXmlFragment('default')
            .toArray()
            .filter((node): node is Y.XmlElement | Y.XmlText => !(node instanceof Y.XmlHook))
            .map((node) => node.clone()),
        );
        fillBlockIds(target, crypto.randomUUID());
        const board = document.getMap<BoardVersion>(boardElementsKey);
        const restored = snapshot.getMap<BoardVersion>(boardElementsKey);
        const bumped = (id: string, element: BoardVersion, isDeleted: boolean) => ({
          ...element,
          isDeleted,
          version: Math.max(board.get(id)?.version ?? 0, element.version ?? 0) + 1,
          versionNonce: Math.floor(Math.random() * 2 ** 31),
          updated: Date.now(),
        });
        for (const [id, element] of board) if (!restored.has(id)) board.set(id, bumped(id, element, true));
        for (const [id, element] of restored) board.set(id, bumped(id, element, Boolean(element.isDeleted)));
      });
    } finally {
      await direct.disconnect();
    }
  }

  async current(itemId: string) {
    const document = new Y.Doc();
    const open = this.hocuspocus.documents.get(itemId);
    if (open) {
      Y.applyUpdate(document, Y.encodeStateAsUpdate(open));
    } else {
      const stored = await this.prisma.noteDocument.findUnique({ where: { itemId }, select: { state: true } });
      if (stored) Y.applyUpdate(document, new Uint8Array(stored.state));
      fillBlockIds(document.getXmlFragment('default'), itemId);
    }
    return document;
  }

  async edit<T>(itemId: string, apply: (document: Y.Doc) => void, read: (document: Y.Doc) => T, context: RealtimeContext & { userId: string }) {
    const rehearse = (document: Y.Doc) => {
      const copy = new Y.Doc();
      Y.applyUpdate(copy, Y.encodeStateAsUpdate(document));
      apply(copy);
      if (Y.encodeStateAsUpdate(copy).byteLength > maxDocumentBytes) throw new PayloadTooLargeException('A page can be at most 5 MB');
      return copy;
    };
    const before = await this.current(itemId);
    const after = rehearse(before);
    if (context.restrictedReferences) {
      const refused = await this.refusedReference(context.userId, documentLinks(before), documentLinks(after));
      if (refused) throw new ForbiddenException(`You cannot add ${refused} you do not have access to`);
    }
    const direct = await this.hocuspocus.openDirectConnection(itemId, { ...context, incremental: true });
    try {
      await this.snapshot(itemId, Y.encodeStateAsUpdate(direct.document!), context.userId, false);
      await direct.transact((document) => {
        rehearse(document);
        apply(document);
      });
      return read(direct.document!);
    } finally {
      await direct.disconnect();
    }
  }

  private async refusedReference(userId: string | null, current: ReturnType<typeof documentLinks>, next: ReturnType<typeof documentLinks>) {
    for (const id of [...next.files].filter((id) => !current.files.has(id))) {
      if (userId === null || !(await this.prisma.item.findFirst({ where: { id, kind: 'FILE', trashedAt: null, ...this.access.itemsOf(userId) }, select: { id: true } }))) return 'files';
    }
    for (const id of [...next.mentions].filter((id) => !current.mentions.has(id))) {
      if (userId === null || !(await this.prisma.item.findFirst({ where: { id, OR: [this.access.itemsOf(userId), this.pages.pagesOf(userId)] }, select: { id: true } }))) return 'references';
    }
    return undefined;
  }

  async recheckAccess() {
    const open = [...this.hocuspocus.documents].flatMap(([name, document]) =>
      [...document.connections.keys()].flatMap((connection) => (connection.context ? [{ name, connection, context: connection.context as RealtimeContext }] : [])),
    );
    const members = open.flatMap(({ context }) => (context.userId === null ? [] : [context]));
    const [liveLinks, signedIn, access] = await Promise.all([
      this.liveShareLinks([...new Set(open.flatMap(({ context }) => (context.userId === null ? [context.shareLinkId] : [])))]),
      this.signedInSessions(members),
      this.pages.openPageAccess([...new Set(open.map(({ name }) => name))], [...new Set(members.map((member) => member.userId))]),
    ]);
    for (const { name, connection, context } of open) {
      if (context.userId === null) {
        if (!liveLinks.has(context.shareLinkId)) connection.close({ code: 4403, reason: 'Access changed' });
        continue;
      }
      if (!signedIn.has(sessionKey(context))) {
        connection.close({ code: 4401, reason: 'Signed out' });
        continue;
      }
      const page = access(name, context.userId);
      if (page?.role !== context.role || !page.permissions.organize !== context.restrictedReferences || page.permissions.share !== context.managesSharing) connection.close({ code: 4403, reason: 'Access changed' });
    }
  }

  private async reportEdits(itemId: string, editors: string[]) {
    const item = await this.prisma.item.findUnique({ where: { id: itemId }, select: { id: true, kind: true, spaceId: true, title: true, note: { select: { slug: true } } } });
    if (!item) return;
    const names = await Promise.all(editors.map((editor) => this.watchers.actorName(this.prisma, editor)));
    await this.watchers.watch(this.prisma, itemId, editors);
    await this.watchers.notify(this.prisma, itemId, null, { title: `${names.join(' and ')} edited “${item.title || 'Untitled'}”`, link: watchedLink(item) }, editors);
  }

  closeShareLink(shareLinkId: string) {
    for (const document of this.hocuspocus.documents.values()) {
      for (const connection of document.connections.keys()) {
        const context = connection.context as RealtimeContext | undefined;
        if (context?.userId === null && context.shareLinkId === shareLinkId) connection.close({ code: 4403, reason: 'Access changed' });
      }
    }
  }

  closePageMember(itemId: string, userId: string) {
    for (const connection of this.hocuspocus.documents.get(itemId)?.connections.keys() ?? []) {
      if (connection.context?.userId === userId) connection.close({ code: 4403, reason: 'Access changed' });
    }
  }

  private removeViewer(document: Document, presenceId: string) {
    const connections = document.getConnections().filter((connection) => presenceIdOf(connection.context as RealtimeContext) === presenceId);
    if (connections.some((connection) => { const context = connection.context as RealtimeContext; return context.userId !== null && context.managesSharing; })) return;
    this.removed.set(`${document.name} ${presenceId}`, Date.now() + removedMs);
    for (const connection of connections) connection.close({ code: 4403, reason: 'Removed' });
  }

  private async session(token: string) {
    const payload = await this.jwt.verifyAsync<AccessTokenPayload>(token, { secret: this.accessTokenSecret, algorithms: ['HS256'] });
    const user = await this.sessions.validate(payload);
    const { signedInAt, user: profile } = await this.prisma.refreshSession.findUniqueOrThrow({ where: { id: payload.sid }, select: { signedInAt: true, user: { select: { displayName: true } } } });
    return { user, signedInAt, name: profile.displayName };
  }

  private async member(token: string, documentName: string) {
    const { user, signedInAt, name } = await this.session(token);
    const found = await this.pages.assertPage(user.id, documentName, 'read');
    const item = await this.prisma.item.findUniqueOrThrow({ where: { id: documentName }, select: { kind: true } });
    if (!pageKinds.includes(item.kind) || found.trashedAt) throw new Error('Only pages and boards can be opened here');
    return { context: { userId: user.id, role: found.role, signedInAt, name, restrictedReferences: !found.permissions.organize, managesSharing: found.permissions.share }, readOnly: found.role === SpaceRole.VIEWER };
  }

  private async guest(credentials: string, documentName: string, viewerKey: string | null, socketId: string) {
    const [code = '', token] = credentials.split(':');
    const link = await this.prisma.shareLink.findFirst({
      where: { ...liveShareLink(code), itemId: documentName, item: { kind: { in: pageKinds }, trashedAt: null } },
      select: { id: true, access: true },
    });
    if (!link) throw new Error('This link has expired or was turned off');
    const viewer = token ? await this.session(token) : null;
    const presenceId = viewer ? `member/${viewer.user.id}` : `guest/${viewerKey && viewerKeyPattern.test(viewerKey) ? viewerKey : socketId}`;
    return { context: { userId: null, shareLinkId: link.id, presenceId, name: viewer?.name ?? 'Guest' }, readOnly: link.access !== ShareAccess.EDIT };
  }

  private async liveShareLinks(ids: string[]) {
    if (ids.length === 0) return new Set<string>();
    const live = await this.prisma.shareLink.findMany({ where: { id: { in: ids }, ...unexpiredLink(), item: { trashedAt: null } }, select: { id: true } });
    return new Set(live.map((link) => link.id));
  }

  private async signedInSessions(members: { userId: string; signedInAt?: Date }[]) {
    if (members.length === 0) return new Set<string>();
    const now = Date.now();
    const live = await this.prisma.refreshSession.findMany({
      where: {
        userId: { in: [...new Set(members.map((member) => member.userId))] },
        expiresAt: { gt: new Date(now) },
        OR: [{ revokedAt: null }, { revokedAt: { gt: new Date(now - refreshReuseGraceMs) } }],
        user: { isActive: true },
      },
      select: { userId: true, signedInAt: true },
    });
    return new Set(live.flatMap((session) => [sessionKey(session), sessionKey({ userId: session.userId })]));
  }

  private upgrade(request: IncomingMessage, socket: Duplex, head: Buffer) {
    const url = new URL(request.url ?? '/', 'http://localhost');
    if (url.pathname !== realtimePath) {
      rejectUpgrade(socket, 404, 'Not Found');
      return;
    }
    if (this.closing) {
      rejectUpgrade(socket, 503, 'Service Unavailable');
      return;
    }
    if (!this.trustedOrigins.includes(request.headers.origin ?? '')) {
      rejectUpgrade(socket, 403, 'Forbidden');
      return;
    }
    this.sockets.handleUpgrade(request, socket, head, (websocket) => {
      const headers = new Headers();
      for (const [key, value] of Object.entries(request.headers)) {
        if (typeof value === 'string') headers.set(key, value);
      }
      const connection = this.hocuspocus.handleConnection(websocket, new Request(new URL(request.url ?? '/', 'http://localhost'), { headers }));
      websocket.on('message', (data: Buffer) => connection.handleMessage(new Uint8Array(data)));
      websocket.on('close', (code: number, reason: Buffer) => connection.handleClose({ code, reason: reason.toString() }));
      websocket.on('error', (error) => this.logger.warn(`Realtime socket error: ${error.message}`));
    });
  }
}
