import { CanActivate, ExecutionContext, ForbiddenException, Injectable, UnauthorizedException } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { Reflector } from '@nestjs/core';
import { JwtService } from '@nestjs/jwt';
import { scopeKey, tokenPrefix, type TokenScope } from '../access-tokens/scopes';
import { TokenAuthenticator } from '../access-tokens/token-authenticator';
import type { AuthenticatedRequest } from './auth.types';
import { JwtStrategy, type AccessTokenPayload } from './jwt.strategy';
import { publicKey } from './public.decorator';

@Injectable()
export class JwtAuthGuard implements CanActivate {
  private readonly accessTokenSecret: string;

  constructor(
    private readonly reflector: Reflector,
    private readonly tokens: TokenAuthenticator,
    private readonly jwt: JwtService,
    private readonly sessions: JwtStrategy,
    config: ConfigService,
  ) {
    this.accessTokenSecret = config.getOrThrow<string>('AUTH_ACCESS_TOKEN_SECRET');
  }

  async canActivate(context: ExecutionContext) {
    if (this.reflector.getAllAndOverride<boolean | undefined>(publicKey, [context.getHandler(), context.getClass()])) return true;
    const request = context.switchToHttp().getRequest<AuthenticatedRequest>();
    const header = request.headers.authorization ?? '';
    if (!header.startsWith(`Bearer ${tokenPrefix}`)) {
      const [, scheme, token] = /(\S+)\s+(\S+)/.exec(header) ?? [];
      if (!token || scheme?.toLowerCase() !== 'bearer') {
        throw new UnauthorizedException();
      }
      const payload = await this.jwt
        .verifyAsync<AccessTokenPayload>(token, { secret: this.accessTokenSecret, algorithms: ['HS256'] })
        .catch(() => {
          throw new UnauthorizedException();
        });
      request.user = await this.sessions.validate(payload);
      return true;
    }
    const user = await this.tokens.authenticate(header.slice('Bearer '.length));
    if (!user) {
      throw new UnauthorizedException();
    }
    const scope = this.reflector.getAllAndOverride<TokenScope | undefined>(scopeKey, [
      context.getHandler(),
      context.getClass(),
    ]);
    if (!scope) {
      throw new ForbiddenException('Access tokens cannot be used for this. Sign in instead.');
    }
    if (!user.scopes?.includes(scope)) {
      throw new ForbiddenException(`This token needs the ${scope} scope`);
    }
    request.user = user;
    return true;
  }
}
