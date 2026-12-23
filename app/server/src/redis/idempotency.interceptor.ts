import { BadRequestException, CallHandler, ConflictException, ExecutionContext, Injectable, NestInterceptor } from '@nestjs/common';
import type { Request, Response } from 'express';
import { of } from 'rxjs';
import type { AuthenticatedUser } from '../auth/auth.types';
import { RedisService } from './redis.service';

const keyPattern = /^[\w-]{8,100}$/;
const running = 'running';
const runningSeconds = 15 * 60;
const keptSeconds = 86_400;

interface Kept {
  status: number;
  type?: string;
  body?: string;
}

@Injectable()
export class IdempotencyInterceptor implements NestInterceptor {
  constructor(private readonly redis: RedisService) {}

  async intercept(context: ExecutionContext, next: CallHandler) {
    const request = context.switchToHttp().getRequest<Request & { user?: AuthenticatedUser }>();
    const header = request.headers['idempotency-key'];
    if (request.method !== 'POST' || !request.user || header === undefined) return next.handle();
    if (typeof header !== 'string' || !keyPattern.test(header)) throw new BadRequestException('An Idempotency-Key is 8 to 100 letters, numbers, hyphens or underscores');
    const key = `idempotency:${request.user.id}:${request.path}:${header}`;
    const stored = await this.redis.run((client) => client.set(key, running, { condition: 'NX', GET: true, expiration: { type: 'EX', value: runningSeconds } }));
    if (stored === undefined) return next.handle();
    const response = context.switchToHttp().getResponse<Response>();
    if (stored === null) {
      this.keep(request, response, key);
      return next.handle();
    }
    if (stored === running) {
      response.setHeader('Retry-After', '1');
      throw new ConflictException('That request is still being handled');
    }
    const { status, type, body } = JSON.parse(String(stored)) as Kept;
    response.status(status).setHeader('Idempotent-Replayed', 'true');
    if (type) response.setHeader('Content-Type', type);
    return of(body !== undefined && type?.includes('json') ? (JSON.parse(body) as unknown) : body);
  }

  private keep(request: Request, response: Response, key: string) {
    const send = response.send.bind(response);
    response.send = (body?: unknown) => {
      if (typeof body !== 'object') {
        const transient = response.statusCode >= 500 || response.statusCode === 429 || !request.complete;
        const kept: Kept = { status: response.statusCode, type: response.getHeader('content-type') as string | undefined, body: body as string | undefined };
        void this.redis.run<unknown>((client) => (transient ? client.del(key) : client.set(key, JSON.stringify(kept), { expiration: { type: 'EX', value: keptSeconds } })));
      }
      return send(body);
    };
  }
}
