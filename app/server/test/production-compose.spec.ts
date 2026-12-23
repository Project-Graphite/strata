import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';

const read = (name: string) => readFileSync(join(__dirname, '..', '..', '..', name), 'utf8');
const compose = read('compose.prod.yaml');
const example = Object.fromEntries(
  [...read('.env.example').matchAll(/^([A-Z_]+)=(.*?)\r?$/gm)].map(([, name, value]) => [name, value]),
);
const references = [...compose.matchAll(/(?<!\$)\$\{([A-Z_]+)(:[?-])?/g)];

describe('Production compose file', () => {
  it('has an example line for every variable it reads', () => {
    expect(Object.keys(example).sort()).toEqual([...new Set(references.map(([, name]) => name))].sort());
  });

  it('requires each needed value and ships no secret', () => {
    for (const secret of ['POSTGRES_PASSWORD', 'AUTH_ACCESS_TOKEN_SECRET', 'DATA_ENCRYPTION_KEY']) {
      expect(example[secret]).toBe('');
    }
    for (const needed of ['APP_URL', 'POSTGRES_PASSWORD', 'AUTH_ACCESS_TOKEN_SECRET', 'DATA_ENCRYPTION_KEY', 'EMAIL_HOST', 'DEFAULT_FROM_EMAIL']) {
      expect(references.filter(([, name]) => name === needed).map(([, , operator]) => operator)).toContain(':?');
    }
  });

  it('names no Graphite address and runs the production image with sign-up left open unless set', () => {
    expect(compose + read('.env.example')).not.toMatch(/graphite/i);
    expect(compose).toContain('target: server');
    expect(compose).toContain('SIGNUP_MODE: ${SIGNUP_MODE:-open}');
    expect(compose).not.toContain('mailpit');
  });
});
