export type Topic = 'items' | 'tasks' | 'subscriptions' | 'spaces' | 'inbox' | 'spending' | 'habits' | 'journal' | 'dashboards' | 'pages' | 'page-details' | 'page-comments' | 'page-databases' | 'task-details';

export interface Change {
  spaceId?: string;
  itemId?: string;
  topic: Topic;
  version?: number;
}

type Counters = Partial<Record<Topic, number>>;

type AuthenticatedRequest = (path: string, init: RequestInit, read: (response: Response) => Promise<unknown>) => Promise<unknown>;

const listeners = new Set<(change?: Change) => void>();
let otherTabs: BroadcastChannel | undefined;

function emit(change?: Change) {
  for (const listener of listeners) listener(change);
}

export function onChange(listener: (change?: Change) => void) {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

export function announceChange() {
  emit();
  otherTabs?.postMessage('changed');
}

async function readChanges(response: Response, receive: (event: Change | { state: Counters | null }) => void) {
  const reader = response.body!.pipeThrough(new TextDecoderStream()).getReader();
  let buffer = '';
  for (;;) {
    const { done, value } = await reader.read();
    if (done) return;
    buffer += value;
    const events = buffer.split('\n\n');
    buffer = events.pop()!;
    for (const event of events) {
      const data = event
        .split('\n')
        .filter((line) => line.startsWith('data: '))
        .map((line) => line.slice('data: '.length))
        .join('\n');
      if (data) receive(JSON.parse(data) as Change | { state: Counters | null });
    }
  }
}

export function watchChanges(request: AuthenticatedRequest) {
  const channel = new BroadcastChannel('strata-changes');
  channel.onmessage = () => emit();
  otherTabs = channel;
  let connection: AbortController | undefined;
  let retry: number | undefined;
  let failures = 0;
  let seen: Counters | null | undefined;

  function receive(event: Change | { state: Counters | null }) {
    if (!('state' in event)) {
      if (seen && event.version !== undefined) seen[event.topic] = event.version;
      emit(event);
      return;
    }
    const before = seen;
    seen = event.state;
    if (before === undefined) return;
    if (!before || !seen) {
      emit();
      return;
    }
    for (const topic of Object.keys({ ...before, ...seen }) as Topic[]) if (before[topic] !== seen[topic]) emit({ topic });
  }

  function connect() {
    pause();
    const controller = new AbortController();
    connection = controller;
    void request('/me/changes', { signal: controller.signal, headers: { Accept: 'text/event-stream' } }, (response) => {
      failures = 0;
      return readChanges(response, receive);
    })
      .catch(() => {
        failures += 1;
      })
      .then(() => {
        if (!controller.signal.aborted) retry = window.setTimeout(connect, Math.min(1_000 * 2 ** failures, 30_000));
      });
  }

  function pause() {
    window.clearTimeout(retry);
    connection?.abort();
  }

  function follow() {
    if (document.visibilityState === 'visible') connect();
    else pause();
  }

  document.addEventListener('visibilitychange', follow);
  const idle = window.requestIdleCallback ? window.requestIdleCallback(follow) : undefined;
  if (idle === undefined) follow();
  return () => {
    document.removeEventListener('visibilitychange', follow);
    if (idle !== undefined) window.cancelIdleCallback(idle);
    pause();
    channel.close();
    otherTabs = undefined;
  };
}
