import type { FailureCode } from '../../server/lib/webhook-types';

const ORIGIN = 'https://api.pluggy.ai';
const MAX_JSON_BYTES = 256 * 1024;
const MAX_API_KEY_LENGTH = 16 * 1024;
const KEY_LIFETIME_MS = 110 * 60 * 1000;
const REQUEST_TIMEOUT_MS = 10_000;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Carries only an allowlisted code; no upstream body, credentials or cause. */
export class ProviderError extends Error {
  constructor(readonly code: FailureCode, readonly retryable: boolean) {
    super('Pluggy request failed.');
    this.name = 'ProviderError';
  }
}

function unavailable(): ProviderError {
  return new ProviderError('provider_unavailable', true);
}

function invalidResponse(): ProviderError {
  return new ProviderError('invalid_provider_response', true);
}

/** Bound decoding and parsing, including a streamed response with no length. */
async function limitedJson(response: Response, signal: AbortSignal): Promise<unknown> {
  if (signal.aborted) throw unavailable();
  const contentLength = response.headers.get('content-length');
  if (contentLength !== null && Number(contentLength) > MAX_JSON_BYTES) {
    void response.body?.cancel().catch(() => undefined);
    throw invalidResponse();
  }
  if (!response.body) throw invalidResponse();
  const reader = response.body.getReader();
  const chunks: Uint8Array[] = [];
  let length = 0;
  try {
    while (true) {
      // Fetch aborts its body too. Keeping this fence also bounds custom fetch
      // implementations and avoids waiting on a stalled body after the deadline.
      const part = await new Promise<ReadableStreamReadResult<Uint8Array>>((resolve, reject) => {
        const aborted = () => {
          void reader.cancel().catch(() => undefined);
          reject(unavailable());
        };
        if (signal.aborted) { aborted(); return; }
        signal.addEventListener('abort', aborted, { once: true });
        reader.read().then(
          (value) => { signal.removeEventListener('abort', aborted); resolve(value); },
          () => { signal.removeEventListener('abort', aborted); reject(unavailable()); },
        );
      });
      if (part.done) break;
      length += part.value.byteLength;
      if (length > MAX_JSON_BYTES) {
        void reader.cancel().catch(() => undefined);
        throw invalidResponse();
      }
      chunks.push(part.value);
    }
    const data = new Uint8Array(length);
    let offset = 0;
    for (const chunk of chunks) { data.set(chunk, offset); offset += chunk.byteLength; }
    try {
      return JSON.parse(new TextDecoder('utf-8', { fatal: true, ignoreBOM: false }).decode(data)) as unknown;
    } catch {
      throw invalidResponse();
    }
  } finally {
    reader.releaseLock();
  }
}

/** Credentials and API keys remain only in this worker instance's memory. */
export function createPluggyReader(
  credentials: { clientId: string; clientSecret: string },
  request: typeof fetch = fetch,
  now: () => number = Date.now,
): { fetchItem(id: string): Promise<unknown> } {
  let cached: { apiKey: string; expiresAt: number } | undefined;
  let authenticating: Promise<string> | undefined;

  async function requestJson(path: string, init: RequestInit): Promise<unknown> {
    const signal = AbortSignal.timeout(REQUEST_TIMEOUT_MS);
    try {
      const response = await request(`${ORIGIN}${path}`, { ...init, redirect: 'error', signal });
      if (signal.aborted) throw unavailable();
      // Native fetch rejects redirects with redirect:error. Reject a redirect
      // returned by an injected implementation as well, without reading its body.
      if (response.redirected || response.status >= 300 && response.status < 400) throw unavailable();
      if (response.status === 401) {
        cached = undefined;
        throw unavailable();
      }
      if (response.status === 404) throw new ProviderError('provider_not_found', false);
      if (!response.ok) throw unavailable();
      return await limitedJson(response, signal);
    } catch (error) {
      if (error instanceof ProviderError) throw error;
      throw unavailable();
    }
  }

  async function apiKey(): Promise<string> {
    if (cached && cached.expiresAt > now()) return cached.apiKey;
    if (authenticating) return authenticating;
    const pending = (async () => {
      if (!credentials.clientId || !credentials.clientSecret) throw unavailable();
      const result = await requestJson('/auth', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify({ clientId: credentials.clientId, clientSecret: credentials.clientSecret }),
      });
      const key = result && typeof result === 'object' && !Array.isArray(result)
        ? (result as Record<string, unknown>).apiKey : undefined;
      if (typeof key !== 'string' || !key || key.length > MAX_API_KEY_LENGTH || /[\u0000-\u0020\u007f]/.test(key)) {
        throw invalidResponse();
      }
      cached = { apiKey: key, expiresAt: now() + KEY_LIFETIME_MS };
      return key;
    })();
    authenticating = pending;
    try { return await pending; }
    finally { if (authenticating === pending) authenticating = undefined; }
  }

  return {
    async fetchItem(id: string): Promise<unknown> {
      // Prevent an untrusted ID from ever changing the path, host or query.
      if (id.length !== 36 || !UUID.test(id)) throw new ProviderError('invalid_provider_response', false);
      const key = await apiKey();
      return requestJson(`/items/${id.toLowerCase()}`, {
        method: 'GET',
        headers: { Accept: 'application/json', 'X-API-KEY': key },
      });
    },
  };
}
