import { isAbortError, sentence } from '../../ui';

export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly retryAfter?: number,
  ) {
    super(sentence(message));
  }
}

class OutageError extends ApiError {
  constructor() {
    super('Strata unavailable', 503);
  }
}

export interface Page<T> {
  page: number;
  totalPages: number;
  totalResults: number;
  results: T[];
}

export const taskPage = (path: string, number: number) => `${path}${path.includes('?') ? '&' : '?'}page=${number}`;

const outageListeners = new Set<() => void>();

export function onOutage(listener: () => void) {
  outageListeners.add(listener);
  return () => {
    outageListeners.delete(listener);
  };
}

function reportOutage() {
  for (const listener of outageListeners) listener();
}

const gatewayStatuses = [500, 502, 503, 504];

const statusMessages: Record<number, string> = {
  400: 'Check the details you entered and try again.',
  401: 'Session ended. Sign in again.',
  403: 'Permission denied',
  404: 'Item unavailable or no access.',
  409: 'Changed elsewhere. Reload and try again.',
  413: 'Too large',
  429: 'Too many attempts. Wait a minute, then try again.',
  500: 'Something went wrong on our side. Try again in a moment.',
};

export const readBlob = (response: Response) => response.blob();

async function readJson(response: Response) {
  const text = await response.text();
  return text ? JSON.parse(text) : null;
}

export async function apiRequest<T>(
  path: string,
  init: RequestInit = {},
  accessToken?: string,
  read: (response: Response) => Promise<unknown> = readJson,
) {
  let response: Response;
  try {
    response = await fetch(`/api/v1${path}`, {
      ...init,
      credentials: 'include',
      headers: {
        ...(typeof init.body === 'string' ? { 'Content-Type': 'application/json' } : {}),
        ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
        ...init.headers,
      },
    });
  } catch (reason) {
    if (isAbortError(reason)) throw reason;
    reportOutage();
    throw new OutageError();
  }
  if (!response.ok) {
    const body = (await response.json().catch(() => null)) as {
      message?: string | string[];
    } | null;
    if (!body?.message && gatewayStatuses.includes(response.status)) {
      reportOutage();
      throw new OutageError();
    }
    const message =
      response.status === 500
        ? undefined
        : Array.isArray(body?.message)
          ? body.message.map(sentence).join(' ')
          : body?.message;
    throw new ApiError(
      message ?? statusMessages[response.status] ?? `Something went wrong (error ${response.status}). Try again.`,
      response.status,
      Number(response.headers.get('Retry-After')) || undefined,
    );
  }
  return (await read(response)) as T;
}
