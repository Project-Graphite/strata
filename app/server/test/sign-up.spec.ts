import { ForbiddenException } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { JwtService } from '@nestjs/jwt';
import { describe, expect, it, vi } from 'vitest';
import { AuthService } from '../src/auth/auth.service';

function serviceWith(settings: Record<string, string>, verified = 1, inviteOnly = false) {
  const user = {
    count: vi.fn().mockResolvedValue(verified),
    findUnique: vi.fn().mockResolvedValue({ id: 'user-id', email: 'taken@example.com', displayName: 'Taken' }),
  };
  const mail = { trySend: vi.fn().mockResolvedValue(true), link: (path: string) => `https://strata.test${path}` };
  return new AuthService(
    { user } as never,
    new JwtService(),
    new ConfigService(settings),
    mail as never,
    {} as never,
    {} as never,
    { get: vi.fn().mockResolvedValue({ inviteOnly }) } as never,
    {} as never,
    {} as never,
    {} as never,
    {} as never,
  );
}

const input = (email: string, invite?: string) => ({ email, handle: 'reader', displayName: 'Reader', password: 'a-long-password', invite });
const google = { email: 'stranger@example.com', displayName: 'Stranger', subject: 'subject' };

describe('Sign-up mode', () => {
  it('is open unless configured otherwise', async () => {
    await expect(serviceWith({}).signUpMode()).resolves.toBe('open');
    await expect(serviceWith({ SIGNUP_MODE: '' }).signUpMode()).resolves.toBe('open');
    await expect(serviceWith({}).register(input('stranger@example.com'))).resolves.toEqual({ registered: true });
  });

  it('refuses a mode it does not know', () => {
    expect(() => serviceWith({ SIGNUP_MODE: 'private' })).toThrow('SIGNUP_MODE must be open, invite or closed');
  });

  it('stays open until one account has been verified', async () => {
    await expect(serviceWith({ SIGNUP_MODE: 'closed' }, 0).signUpMode()).resolves.toBe('open');
    await expect(serviceWith({ SIGNUP_MODE: 'closed' }).signUpMode()).resolves.toBe('closed');
  });

  it('refuses every new account while closed, with or without an invite link or Google', async () => {
    const service = serviceWith({ SIGNUP_MODE: 'closed' });

    await expect(service.register(input('stranger@example.com'))).rejects.toThrow('Sign-up is closed');
    await expect(service.register(input('stranger@example.com', 'invite-code'))).rejects.toThrow(ForbiddenException);
    await expect(service.registerWithGoogle(google)).rejects.toThrow('Sign-up is closed');
  });

  it('lets only invited addresses register while by invitation', async () => {
    const service = serviceWith({ SIGNUP_MODE: 'invite', INVITED_EMAILS: ' Friend@Example.com , other@example.com' });

    await expect(service.register(input('friend@example.com'))).resolves.toEqual({ registered: true });
    await expect(service.register(input('stranger@example.com', 'invite-code'))).rejects.toThrow('Sign-up is by invitation');
    await expect(service.registerWithGoogle(google)).rejects.toThrow('Sign-up is by invitation');
  });

  it('keeps the invite-only site setting on top of the mode', async () => {
    const service = serviceWith({ SIGNUP_MODE: 'invite', INVITED_EMAILS: 'friend@example.com' }, 1, true);

    await expect(service.register(input('friend@example.com'))).rejects.toThrow('invite-only');
  });
});
