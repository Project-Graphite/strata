import {
  Body,
  Controller,
  Get,
  HttpCode,
  Post,
  Req,
  Res,
  UnauthorizedException,
} from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import type { Request, Response } from 'express';
import { GoogleAuthService } from '../google/google-auth.service';
import { RateLimit } from '../redis/rate-limit.guard';
import { AuthService, refreshLifetimeMs } from './auth.service';
import type { AuthenticatedUser } from './auth.types';
import { CurrentUser } from './current-user.decorator';
import { deviceHash, deviceLabel, newDeviceId, type Device } from './device';
import { ChangePasswordDto, CompleteSignInDto, EmailDto, ResetPasswordDto } from './dto/account.dto';
import { GoogleConnectDto, GoogleExistingDto, GoogleFinishDto, GoogleStartDto } from './dto/google.dto';
import { LoginDto } from './dto/login.dto';
import { RegisterDto } from './dto/register.dto';
import { VerifyEmailDto } from './dto/verify-email.dto';
import { Public } from './public.decorator';

const refreshCookie = 'strata_refresh';
const deviceCookie = 'strata_device';
const googleCookie = 'strata_google';
const deviceLifetimeMs = 400 * 24 * 60 * 60 * 1000;

@Controller('auth')
export class AuthController {
  constructor(
    private readonly auth: AuthService,
    private readonly config: ConfigService,
    private readonly google: GoogleAuthService,
  ) {}

  @Public()
  @Get('sign-up')
  async signUp() {
    return { mode: await this.auth.signUpMode() };
  }

  @Public()
  @Post('register')
  @RateLimit('register', 5, 3_600)
  register(@Body() input: RegisterDto) {
    return this.auth.register(input);
  }

  @Public()
  @Post('verify-email')
  @RateLimit('verify-email', 20, 3_600)
  verifyEmail(@Body() input: VerifyEmailDto) {
    return this.auth.verifyEmail(input.token);
  }

  @Public()
  @Post('resend-verification')
  @HttpCode(204)
  @RateLimit('resend-verification', 5, 3_600)
  async resendVerification(@Body() input: EmailDto) {
    await this.auth.resendVerification(input.email);
  }

  @Public()
  @Post('forgot-password')
  @HttpCode(204)
  @RateLimit('forgot-password', 5, 3_600)
  async forgotPassword(@Body() input: EmailDto) {
    await this.auth.requestPasswordReset(input.email);
  }

  @Public()
  @Post('reset-password')
  @HttpCode(204)
  @RateLimit('reset-password', 10, 3_600)
  async resetPassword(@Body() input: ResetPasswordDto) {
    await this.auth.resetPassword(input.token, input.password);
  }

  @Public()
  @Post('login')
  @RateLimit('login', 10, 900)
  async login(
    @Body() input: LoginDto,
    @Req() request: Request,
    @Res({ passthrough: true }) response: Response,
  ) {
    this.assertNotCrossSite(request);
    const result = await this.auth.login(input, this.device(request, response));
    if ('challenge' in result) {
      return { twoStep: true, challenge: result.challenge };
    }
    this.setRefreshCookie(response, result.session.refreshToken);
    return { accessToken: result.session.accessToken, user: result.session.user };
  }

  @Public()
  @Post('two-step')
  @RateLimit('two-step', 10, 900)
  async completeTwoStep(
    @Body() input: CompleteSignInDto,
    @Req() request: Request,
    @Res({ passthrough: true }) response: Response,
  ) {
    this.assertNotCrossSite(request);
    const session = await this.auth.completeTwoStep(input.challenge, input.code, this.device(request, response));
    this.setRefreshCookie(response, session.refreshToken);
    return { accessToken: session.accessToken, user: session.user };
  }

  @Post('password')
  @RateLimit('change-password', 10, 3_600)
  async changePassword(
    @CurrentUser() user: AuthenticatedUser,
    @Body() input: ChangePasswordDto,
    @Req() request: Request,
    @Res({ passthrough: true }) response: Response,
  ) {
    this.assertTrustedOrigin(request);
    const session = await this.auth.changePassword(
      user.id,
      { password: input.currentPassword, code: input.code },
      input.newPassword,
      this.device(request, response),
    );
    this.setRefreshCookie(response, session.refreshToken);
    return { accessToken: session.accessToken, user: session.user };
  }

  @Public()
  @Post('refresh')
  @RateLimit('refresh', 600, 900, { name: refreshCookie, limit: 20 })
  async refresh(
    @Req() request: Request,
    @Res({ passthrough: true }) response: Response,
  ) {
    this.assertTrustedOrigin(request);
    const token = request.cookies[refreshCookie] as string | undefined;
    if (!token) {
      throw new UnauthorizedException();
    }
    const session = await this.auth.refresh(token);
    this.setRefreshCookie(response, session.refreshToken);
    return { accessToken: session.accessToken, user: session.user };
  }

  @Public()
  @Post('logout')
  async logout(
    @Req() request: Request,
    @Res({ passthrough: true }) response: Response,
  ) {
    this.assertTrustedOrigin(request);
    await this.auth.logout(request.cookies[refreshCookie] as string | undefined);
    response.clearCookie(refreshCookie, { path: '/api/v1/auth' });
    return { loggedOut: true };
  }

  @Public()
  @Get('google')
  googleConfig() {
    return this.google.config();
  }

  @Public()
  @Post('google/start')
  @RateLimit('google-start', 30, 900)
  startGoogle(@Body() input: GoogleStartDto, @Req() request: Request, @Res({ passthrough: true }) response: Response) {
    this.assertNotCrossSite(request);
    const { url, flow } = this.google.begin('sign-in', { invite: input.invite });
    this.setGoogleCookie(response, flow);
    return { url };
  }

  @Post('google/connect')
  @RateLimit('google-connect', 30, 3_600)
  async connectGoogle(@CurrentUser() user: AuthenticatedUser, @Body() input: GoogleConnectDto, @Res({ passthrough: true }) response: Response) {
    const { url, flow } = await this.google.connect(user.id, input.purpose, input.returnTo);
    this.setGoogleCookie(response, flow);
    return { url };
  }

  @Public()
  @Post('google/finish')
  @RateLimit('google-finish', 30, 900)
  async finishGoogle(@Body() input: GoogleFinishDto, @Req() request: Request, @Res({ passthrough: true }) response: Response) {
    this.assertNotCrossSite(request);
    const result = await this.withGoogleCookie(request, response, (sealed) => this.google.finish(sealed, input, this.device(request, response)));
    if ('pending' in result) {
      this.setGoogleCookie(response, result.pending);
      return { choose: result.reason, email: result.email };
    }
    return this.googleSession(response, result);
  }

  @Public()
  @Post('google/existing')
  @RateLimit('login', 10, 900)
  async linkGoogleToExisting(@Body() input: GoogleExistingDto, @Req() request: Request, @Res({ passthrough: true }) response: Response) {
    this.assertNotCrossSite(request);
    const sealed = request.cookies[googleCookie] as string | undefined;
    const result = await this.google.linkExisting(sealed, { login: input.login ?? input.email!, password: input.password, code: input.code }, this.device(request, response));
    if ('twoStep' in result) return result;
    response.clearCookie(googleCookie, { path: '/api/v1/auth' });
    return this.googleSession(response, result);
  }

  @Public()
  @Post('google/new')
  @RateLimit('register', 5, 3_600)
  async createFromGoogle(@Req() request: Request, @Res({ passthrough: true }) response: Response) {
    this.assertNotCrossSite(request);
    const result = await this.withGoogleCookie(request, response, (sealed) => this.google.createFromPending(sealed, this.device(request, response)));
    return this.googleSession(response, result);
  }

  private async withGoogleCookie<T>(request: Request, response: Response, work: (sealed: string | undefined) => Promise<T>) {
    try {
      return await work(request.cookies[googleCookie] as string | undefined);
    } finally {
      response.clearCookie(googleCookie, { path: '/api/v1/auth' });
    }
  }

  private googleSession<T extends object>(response: Response, result: T | { challenge: string } | { session: { accessToken: string; refreshToken: string; user: unknown } }) {
    if ('challenge' in result) return { twoStep: true, challenge: result.challenge };
    if ('session' in result) {
      this.setRefreshCookie(response, result.session.refreshToken);
      return { accessToken: result.session.accessToken, user: result.session.user };
    }
    return result;
  }

  private setGoogleCookie(response: Response, flow: string) {
    response.cookie(googleCookie, flow, {
      httpOnly: true,
      maxAge: 10 * 60 * 1000,
      path: '/api/v1/auth',
      sameSite: 'lax',
      secure: this.config.getOrThrow<string>('APP_URL').startsWith('https://'),
    });
  }

  private device(request: Request, response: Response): Device {
    let id = request.cookies[deviceCookie] as string | undefined;
    if (!id || !/^[\w-]{43}$/.test(id)) {
      id = newDeviceId();
      response.cookie(deviceCookie, id, {
        httpOnly: true,
        maxAge: deviceLifetimeMs,
        path: '/api/v1/auth',
        sameSite: 'strict',
        secure: this.config.getOrThrow<string>('APP_URL').startsWith('https://'),
      });
    }
    return { hash: deviceHash(id), label: deviceLabel(request.headers['user-agent']), address: request.ip };
  }

  private setRefreshCookie(response: Response, token: string) {
    response.cookie(refreshCookie, token, {
      httpOnly: true,
      maxAge: refreshLifetimeMs,
      path: '/api/v1/auth',
      sameSite: 'strict',
      secure: this.config.getOrThrow<string>('APP_URL').startsWith('https://'),
    });
  }

  private assertTrustedOrigin(request: Request) {
    if (!request.headers.origin || !this.trusted(request.headers.origin)) {
      throw new UnauthorizedException('Request origin is not trusted');
    }
  }

  private assertNotCrossSite(request: Request) {
    if (request.headers.origin && !this.trusted(request.headers.origin)) {
      throw new UnauthorizedException('Request origin is not trusted');
    }
  }

  private trusted(origin: string) {
    return (this.config.get<string>('AUTH_TRUSTED_ORIGINS')?.split(',') ?? []).includes(origin);
  }
}
