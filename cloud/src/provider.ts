import type { FailureCode } from '../../server/lib/webhook-types';
import { normalizeAccounts, normalizeTransactionsPage, validateAfter } from './bank-normalizers';
import type { BankAccount, TransactionsPage } from './bank-normalizers';
export type { BankAccount, BankTransaction, TransactionsPage } from './bank-normalizers';

const ORIGIN = 'https://api.pluggy.ai';
const MAX_JSON_BYTES = 256 * 1024;
const MAX_BANK_JSON_BYTES = 1024 * 1024;
const MAX_API_KEY_LENGTH = 16 * 1024;
const KEY_LIFETIME_MS = 110 * 60 * 1000;
const REQUEST_TIMEOUT_MS = 10_000;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const PLUGGY_OAUTH_REDIRECT_URI = 'https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev/open-finance/oauth-return';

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
async function limitedJson(response: Response, signal: AbortSignal, maximum: number): Promise<unknown> {
  if (signal.aborted) throw unavailable();
  const contentLength = response.headers.get('content-length');
  if (contentLength !== null && Number(contentLength) > maximum) {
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
      if (length > maximum) {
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
) {
  let cached: { apiKey: string; expiresAt: number } | undefined;
  let authenticating: Promise<string> | undefined;

  async function requestJson(path: string, init: RequestInit, maximum = MAX_JSON_BYTES, discardResponse = false): Promise<unknown> {
    const signal = AbortSignal.timeout(REQUEST_TIMEOUT_MS);
    try {
      const response = await request(`${ORIGIN}${path}`, { ...init, redirect: 'manual', signal });
      if (signal.aborted) throw unavailable();
      // Workers implements follow/manual, not redirect:error. Keep credentials
      // on the fixed origin by returning and rejecting every 3xx ourselves.
      if (response.redirected || response.status >= 300 && response.status < 400) throw unavailable();
      if (response.status === 401) {
        cached = undefined;
        throw unavailable();
      }
      if (response.status === 404 && path !== '/auth') throw new ProviderError('provider_not_found', false);
      if (!response.ok) throw unavailable();
      if (discardResponse) {
        void response.body?.cancel().catch(() => undefined);
        return undefined;
      }
      return await limitedJson(response, signal, maximum);
    } catch (error) {
      if (error instanceof ProviderError) throw error;
      throw unavailable();
    }
  }

  function identifier(value: string): string {
    if (typeof value !== 'string' || value.length !== 36 || !UUID.test(value)) {
      throw new ProviderError('invalid_provider_response', false);
    }
    return value.toLowerCase();
  }
  function normalized<T>(decode: () => T): T {
    try { return decode(); } catch { throw invalidResponse(); }
  }
  async function authorized(path: string, method = 'GET', body?: object, maximum = MAX_JSON_BYTES, discardResponse = false) {
    const key = await apiKey();
    return requestJson(path, {
      method,
      headers: { Accept: 'application/json', 'X-API-KEY': key, ...(body ? { 'Content-Type': 'application/json' } : {}) },
      ...(body ? { body: JSON.stringify(body) } : {}),
    }, maximum, discardResponse);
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
      return authorized(`/items/${identifier(id)}`);
    },
    async createConnectToken(clientUserId: string, itemId?: string, oauthRedirectUri?: string): Promise<{ accessToken: string }> {
      if (typeof clientUserId !== 'string' || !clientUserId || clientUserId.length > 160 || /[\u0000-\u0020\u007f]/.test(clientUserId)
        || oauthRedirectUri !== undefined && oauthRedirectUri !== PLUGGY_OAUTH_REDIRECT_URI) {
        throw new ProviderError('invalid_provider_response', false);
      }
      const relatedItem = itemId === undefined ? undefined : identifier(itemId);
      const result = await authorized('/connect_token', 'POST', {
        ...(relatedItem === undefined ? {} : { itemId: relatedItem }),
        options: { clientUserId, avoidDuplicates: true, ...(oauthRedirectUri === undefined ? {} : { oauthRedirectUri }) },
      });
      const token = result && typeof result === 'object' && !Array.isArray(result)
        ? (result as Record<string, unknown>).accessToken : undefined;
      if (typeof token !== 'string' || !token || token.length > 32 * 1024 || /[\u0000-\u0020\u007f]/.test(token)) throw invalidResponse();
      return { accessToken: token };
    },
    async fetchAccounts(itemId: string): Promise<BankAccount[]> {
      const requested = identifier(itemId);
      const result = await authorized(`/accounts?${new URLSearchParams({ itemId: requested })}`, 'GET', undefined, MAX_BANK_JSON_BYTES);
      return normalized(() => normalizeAccounts(result, requested));
    },
    async fetchTransactionsPage(accountId: string, after?: string, fallbackCurrency?: string): Promise<TransactionsPage> {
      const requested = identifier(accountId);
      let cursor: string | undefined;
      if (after !== undefined) {
        try { cursor = validateAfter(after); }
        catch { throw new ProviderError('invalid_provider_response', false); }
      }
      if (fallbackCurrency !== undefined && (fallbackCurrency.length !== 3 || !/^[A-Z]{3}$/.test(fallbackCurrency))) throw new ProviderError('invalid_provider_response', false);
      const query = new URLSearchParams({ accountId: requested });
      if (cursor !== undefined) query.set('after', cursor);
      const result = await authorized(`/v2/transactions?${query}`, 'GET', undefined, MAX_BANK_JSON_BYTES);
      const page = normalized(() => normalizeTransactionsPage(result, requested, fallbackCurrency));
      if (cursor !== undefined && page.nextAfter === cursor) throw invalidResponse();
      return page;
    },
    async deleteItem(itemId: string): Promise<void> {
      await authorized(`/items/${identifier(itemId)}`, 'DELETE', undefined, MAX_JSON_BYTES, true);
    },
  };
}
