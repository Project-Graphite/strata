import { Global, Module } from '@nestjs/common';
import { APP_INTERCEPTOR } from '@nestjs/core';
import { IdempotencyInterceptor } from './idempotency.interceptor';
import { RateLimitGuard } from './rate-limit.guard';
import { RedisService } from './redis.service';

@Global()
@Module({
  providers: [RedisService, RateLimitGuard, { provide: APP_INTERCEPTOR, useClass: IdempotencyInterceptor }],
  exports: [RedisService, RateLimitGuard],
})
export class RedisModule {}
