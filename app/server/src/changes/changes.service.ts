import { Injectable, Logger, OnApplicationBootstrap } from '@nestjs/common';
import { AsyncLocalStorage } from 'node:async_hooks';
import type { NextFunction, Request, Response } from 'express';
import { Observable } from 'rxjs';
import type { RedisClientType } from 'redis';
import { PrismaService } from '../prisma/prisma.service';
import { RedisService } from '../redis/redis.service';

export type Topic = 'items' | 'tasks' | 'subscriptions' | 'spaces' | 'inbox' | 'spending' | 'habits' | 'journal' | 'dashboards' | 'pages' | 'page-details' | 'page-comments' | 'page-databases' | 'task-details';

export interface Change {
  spaceId?: string;
  itemId?: string;
  topic: Topic;
  version?: number;
}

type Counters = Partial<Record<Topic, number>>;

type Nudge = { topic: Topic; itemId?: string } & ({ spaceId: string } | { userId: string });

interface Batch {
  nudges: Nudge[];
  sent: boolean;
}

const changesChannel = 'changes';
const stateSeconds = 60 * 86_400;
const stateKey = (userId: string) => `changes:state:${userId}`;

@Injectable()
export class ChangesService implements OnApplicationBootstrap {
  private readonly logger = new Logger(ChangesService.name);
  private readonly listeners = new Map<string, Set<(change: Change) => void>>();
  private readonly pending = new AsyncLocalStorage<Batch>();
  private subscriber?: RedisClientType;

  constructor(
    private readonly prisma: PrismaService,
    private readonly redis: RedisService,
  ) {}

  onApplicationBootstrap() {
    void this.redis.subscribe(changesChannel, (message) => this.deliver(message)).then((subscriber) => {
      this.subscriber = subscriber;
    });
  }

  notify(topic: Topic, audience: ({ spaceId: string } | { userId: string }) & { itemId?: string }) {
    const nudge = { topic, ...audience };
    const batch = this.pending.getStore();
    if (batch && !batch.sent) batch.nudges.push(nudge);
    else void this.publish([nudge]);
  }

  afterResponse = (_request: Request, response: Response, next: NextFunction) => {
    const batch: Batch = { nudges: [], sent: false };
    response.on('finish', () => this.send(batch));
    this.pending.run(batch, next);
  };

  async afterWork<T>(work: () => Promise<T>) {
    const batch: Batch = { nudges: [], sent: false };
    try {
      return await this.pending.run(batch, work);
    } finally {
      this.send(batch);
    }
  }

  of(userId: string) {
    return new Observable<Change>((subscriber) => {
      const listener = (change: Change) => subscriber.next(change);
      const listening = this.listeners.get(userId) ?? new Set();
      listening.add(listener);
      this.listeners.set(userId, listening);
      return () => {
        listening.delete(listener);
        if (listening.size === 0) this.listeners.delete(userId);
      };
    });
  }

  async state(userId: string): Promise<Counters | null> {
    const counters = await this.redis.run((client) => client.hGetAll(stateKey(userId)));
    return counters ? Object.fromEntries(Object.entries(counters).map(([topic, count]) => [topic, Number(count)])) : null;
  }

  follow(userId: string) {
    return new Observable<Change | { state: Counters | null }>((subscriber) => {
      let early: Change[] | undefined = [];
      const listening = this.of(userId).subscribe((change) => (early ? early.push(change) : subscriber.next(change)));
      void this.state(userId).then((state) => {
        subscriber.next({ state });
        for (const change of early ?? []) subscriber.next(change);
        early = undefined;
      });
      return listening;
    });
  }

  private send(batch: Batch) {
    batch.sent = true;
    void this.publish(batch.nudges);
  }

  private async publish(nudges: Nudge[]) {
    try {
      for (const key of new Set(nudges.map((nudge) => JSON.stringify(nudge)))) {
        const nudge = JSON.parse(key) as Nudge;
        if (nudge.itemId && ['page-details', 'page-comments', 'page-databases', 'pages'].includes(nudge.topic)) {
          const recipients = await this.prisma.pageGrant.findMany({ where: { itemId: nudge.itemId, item: { kind: { in: ['NOTE', 'BOARD'] }, trashedAt: null, archivedAt: null } }, select: { userId: true } });
          await this.broadcast(recipients.map((recipient) => recipient.userId), { topic: nudge.topic, itemId: nudge.itemId });
        }
        const item = nudge.itemId ? { itemId: nudge.itemId } : {};
        if ('userId' in nudge) await this.broadcast([nudge.userId], { topic: nudge.topic, ...item });
        else await this.broadcast((await this.prisma.spaceMember.findMany({ where: { spaceId: nudge.spaceId }, select: { userId: true } })).map((member) => member.userId), { spaceId: nudge.spaceId, topic: nudge.topic, ...item });
      }
    } catch (error) {
      this.logger.error('Could not send change nudges', error);
    }
  }

  private async broadcast(userIds: string[], change: Change) {
    const counted = await this.redis.run((client) => {
      const commands = client.multi();
      for (const userId of userIds) commands.hIncrBy(stateKey(userId), change.topic, 1).expire(stateKey(userId), stateSeconds);
      return commands.exec();
    });
    const message = JSON.stringify({ userIds, change, versions: counted && userIds.map((_userId, index) => Number(counted[index * 2])) });
    const published = await this.redis.run((client) => client.publish(changesChannel, message));
    if (published === undefined || !this.subscriber?.isReady) this.deliver(message);
  }

  private deliver(message: string) {
    const { change, userIds, versions } = JSON.parse(message) as { change: Change; userIds: string[]; versions?: number[] };
    userIds.forEach((userId, index) => {
      const delivered = versions ? { ...change, version: versions[index] } : change;
      for (const listener of this.listeners.get(userId) ?? []) listener(delivered);
    });
  }
}
