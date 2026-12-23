import { afterEach, describe, expect, it, vi } from 'vitest';
import { onChange, watchChanges } from '../../../frontend/src/shared/api/changes';

describe('live changes in the web app', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('refetches only the topics whose counter moved while it was away, and everything without counters', async () => {
    let visibility: () => void = () => undefined;
    const document = { visibilityState: 'visible', addEventListener: (_type: string, listener: () => void) => (visibility = listener), removeEventListener: () => undefined };
    vi.stubGlobal('document', document);
    vi.stubGlobal('window', { setTimeout, clearTimeout });
    vi.stubGlobal('BroadcastChannel', class { close() {} });
    const streams = [
      [{ state: { tasks: 1, inbox: 4 } }, { topic: 'tasks', version: 2 }],
      [{ state: { tasks: 2, inbox: 5, habits: 1 } }],
      [{ state: null }],
    ];
    const request = (_path: string, _init: RequestInit, read: (response: Response) => Promise<unknown>) => {
      const events = streams.shift();
      return events ? read(new Response(events.map((event) => `data: ${JSON.stringify(event)}\n\n`).join(''))) : new Promise(() => undefined);
    };
    const heard: unknown[] = [];
    const unsubscribe = onChange((change) => heard.push(change));
    const comeBack = async (expected: unknown[]) => {
      heard.length = 0;
      document.visibilityState = 'hidden';
      visibility();
      document.visibilityState = 'visible';
      visibility();
      await vi.waitFor(() => expect(heard).toEqual(expected));
    };

    const stop = watchChanges(request);
    await vi.waitFor(() => expect(heard).toEqual([{ topic: 'tasks', version: 2 }]));
    await comeBack([{ topic: 'inbox' }, { topic: 'habits' }]);
    await comeBack([undefined]);

    stop();
    unsubscribe();
  });
});
