import { BadRequestException, Body, Controller, ExecutionContext, Global, HttpCode, HttpException, INestApplication, Module, Post, Res } from '@nestjs/common';
import { APP_GUARD } from '@nestjs/core';
import { Test } from '@nestjs/testing';
import type { Response } from 'express';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { RedisModule } from '../src/redis/redis.module';
import { RedisService } from '../src/redis/redis.service';

const stored = new Map<string, string>();
let down = false;
const client = {
  set: (key: string, value: string, options: { condition?: 'NX' }) => {
    const previous = stored.get(key) ?? null;
    if (!options.condition || previous === null) stored.set(key, value);
    return Promise.resolve(options.condition ? previous : 'OK');
  },
  del: (key: string) => Promise.resolve(Number(stored.delete(key))),
};

let runs = 0;
let release = () => undefined as void;

@Controller('probe')
class ProbeController {
  @Post()
  make(@Body() body: { name: string }) {
    runs += 1;
    return { name: body.name, run: runs };
  }

  @Post('empty')
  @HttpCode(204)
  empty() {
    runs += 1;
  }

  @Post('refused')
  refused() {
    runs += 1;
    throw new BadRequestException(`Refused ${runs}`);
  }

  @Post('broken')
  broken(@Res({ passthrough: true }) response: Response) {
    runs += 1;
    response.status(503);
    return { run: runs };
  }

  @Post('busy')
  busy() {
    runs += 1;
    throw new HttpException('Busy', 429);
  }

  @Post('slow')
  async slow() {
    runs += 1;
    await new Promise<void>((resolve) => (release = resolve));
    return { run: runs };
  }
}

@Global()
@Module({})
class NoLimits {}

describe('Idempotency-Key', () => {
  let app: INestApplication;
  let base: string;

  beforeAll(async () => {
    const module = await Test.createTestingModule({
      imports: [NoLimits, RedisModule],
      controllers: [ProbeController],
      providers: [
        {
          provide: APP_GUARD,
          useValue: {
            canActivate: (context: ExecutionContext) => {
              const request = context.switchToHttp().getRequest<{ headers: Record<string, string>; user?: object }>();
              if (request.headers['x-user']) request.user = { id: request.headers['x-user'] };
              return true;
            },
          },
        },
      ],
    })
      .overrideProvider(RedisService)
      .useValue({ run: (operation: (redis: typeof client) => Promise<unknown>) => (down ? Promise.resolve(undefined) : operation(client)) })
      .compile();
    app = module.createNestApplication({ logger: false });
    await app.listen(0, '127.0.0.1');
    base = await app.getUrl();
  });

  afterAll(() => app.close());

  beforeEach(() => {
    stored.clear();
    down = false;
    runs = 0;
  });

  async function post(path: string, key?: string, user: string | null = 'ada') {
    const response = await fetch(`${base}${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...(user ? { 'x-user': user } : {}), ...(key ? { 'Idempotency-Key': key } : {}) },
      body: JSON.stringify({ name: 'Milk' }),
    });
    const text = await response.text();
    return { status: response.status, replayed: response.headers.get('idempotent-replayed'), retryAfter: response.headers.get('retry-after'), body: text ? (JSON.parse(text) as unknown) : null };
  }

  it('runs a request once and answers a repeat with the same status and body', async () => {
    const first = await post('/probe', 'key-00000001');
    expect(first).toMatchObject({ status: 201, replayed: null, body: { name: 'Milk', run: 1 } });
    expect(await post('/probe', 'key-00000001')).toEqual({ ...first, replayed: 'true' });
    expect(await post('/probe', 'key-00000001', 'bo')).toMatchObject({ replayed: null, body: { run: 2 } });
    expect(await post('/probe/empty', 'key-00000001')).toMatchObject({ status: 204, body: null });
    expect(await post('/probe/empty', 'key-00000001')).toMatchObject({ status: 204, replayed: 'true', body: null });
    expect(runs).toBe(3);
  });

  it('keeps a refusal but not a server failure or a passing one', async () => {
    const refused = await post('/probe/refused', 'key-00000002');
    expect(await post('/probe/refused', 'key-00000002')).toEqual({ ...refused, replayed: 'true' });
    expect(runs).toBe(1);
    for (const path of ['/probe/broken', '/probe/busy']) {
      await post(path, 'key-00000003');
      expect((await post(path, 'key-00000003')).replayed).toBeNull();
    }
    expect(runs).toBe(5);
  });

  it('turns away a repeat while the first request is still running', async () => {
    const first = post('/probe/slow', 'key-00000004');
    await expect.poll(() => runs).toBe(1);
    expect(await post('/probe/slow', 'key-00000004')).toMatchObject({ status: 409, retryAfter: '1' });
    release();
    expect((await first).body).toEqual({ run: 1 });
    expect(await post('/probe/slow', 'key-00000004')).toMatchObject({ replayed: 'true', body: { run: 1 } });
  });

  it('runs every time without a key, without a signed-in user or without Redis, and refuses a malformed key', async () => {
    await post('/probe');
    await post('/probe');
    await post('/probe', 'key-00000005', null);
    await post('/probe', 'key-00000005', null);
    down = true;
    await post('/probe', 'key-00000005');
    expect(await post('/probe', 'key-00000005')).toMatchObject({ status: 201, replayed: null });
    expect(runs).toBe(6);
    expect((await post('/probe', 'short')).status).toBe(400);
  });
});
