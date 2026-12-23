import { Controller, Get, HttpException, HttpStatus, MessageEvent, Sse, SseSignal } from '@nestjs/common';
import { finalize, interval, map, merge, Observable, takeUntil, timer } from 'rxjs';
import { AuthenticatedUser } from '../auth/auth.types';
import { CurrentUser } from '../auth/current-user.decorator';
import { sseStreams } from '../metrics/metrics';
import { ChangesService } from './changes.service';

const heartbeatMs = 25_000;
const streamLifetimeMs = 15 * 60_000;
const maxStreamsPerUser = 5;

@Controller('me/changes')
export class ChangesController {
  private readonly openStreams = new Map<string, Set<AbortSignal>>();

  constructor(private readonly changes: ChangesService) {}

  @Get('state')
  async state(@CurrentUser() user: AuthenticatedUser) {
    return { state: await this.changes.state(user.id) };
  }

  @Sse()
  stream(@CurrentUser() user: AuthenticatedUser, @SseSignal() signal: AbortSignal): Observable<MessageEvent> {
    const streams = this.openStreams.get(user.id) ?? new Set<AbortSignal>();
    if (streams.size >= maxStreamsPerUser) {
      throw new HttpException('Too many open live update streams. Close another tab and try again.', HttpStatus.TOO_MANY_REQUESTS);
    }
    streams.add(signal);
    this.openStreams.set(user.id, streams);
    sseStreams.inc();
    const release = () => {
      if (!streams.delete(signal)) return;
      sseStreams.dec();
      if (streams.size === 0) this.openStreams.delete(user.id);
    };
    signal.addEventListener('abort', release, { once: true });
    return merge(
      this.changes.follow(user.id).pipe(map((data) => ({ data }))),
      interval(heartbeatMs).pipe(map(() => ({ comment: 'heartbeat' }))),
    ).pipe(takeUntil(timer(streamLifetimeMs)), finalize(release));
  }
}
