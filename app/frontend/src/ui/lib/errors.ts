export function isAbortError(reason: unknown) {
  return reason instanceof DOMException && reason.name === 'AbortError';
}

export const sentence = (text: string) => (/[.!?…]$/.test(text) ? text : `${text}.`);

export function errorMessage(reason: unknown, fallback: string) {
  return reason instanceof Error ? reason.message : sentence(fallback);
}
