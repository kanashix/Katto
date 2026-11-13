import type { AuthenticatedUser } from './auth';
import { MissingPluggyConfiguration } from './pluggy';

interface TokenClient {
  createConnectToken(
    itemId: undefined,
    options: { clientUserId: string; avoidDuplicates: boolean },
  ): Promise<{ accessToken: string }>;
}

type Dependencies = {
  authenticate: (request: Request) => Promise<AuthenticatedUser | null>;
  client: () => TokenClient;
  limit: (userId: string) => number;
};

const MAX_BODY_BYTES = 4096;
const headers = { 'Cache-Control': 'no-store', Pragma: 'no-cache', Vary: 'Authorization, Cookie' };
const json = (body: object, status: number, extra: Record<string, string> = {}) =>
  Response.json(body, { status, headers: { ...headers, ...extra } });

class InvalidBody extends Error {
  constructor(readonly status: number) { super('Invalid request.'); }
}

async function readBody(request: Request): Promise<Record<string, unknown>> {
  if (!request.body) return {};
  if (request.headers.get('content-type')?.split(';')[0].trim().toLowerCase() !== 'application/json') {
    throw new InvalidBody(415);
  }
  if (Number(request.headers.get('content-length')) > MAX_BODY_BYTES) throw new InvalidBody(413);
  const reader = request.body.getReader();
  let bytes = 0;
  let text = '';
  const decoder = new TextDecoder('utf-8', { fatal: true });
  try {
    while (true) {
      const part = await reader.read();
      if (part.done) break;
      bytes += part.value.byteLength;
      if (bytes > MAX_BODY_BYTES) {
        await reader.cancel();
        throw new InvalidBody(413);
      }
      text += decoder.decode(part.value, { stream: true });
    }
    text += decoder.decode();
    const body: unknown = JSON.parse(text);
    if (!body || typeof body !== 'object' || Array.isArray(body)) throw new InvalidBody(400);
    const record = body as Record<string, unknown>;
    if (Object.keys(record).some((key) => key !== 'clientUserId')) throw new InvalidBody(400);
    if ('clientUserId' in record && (
      typeof record.clientUserId !== 'string' || !record.clientUserId.trim() || record.clientUserId.length > 160
    )) throw new InvalidBody(400);
    return record;
  } catch (error) {
    if (error instanceof InvalidBody) throw error;
    throw new InvalidBody(400);
  } finally {
    reader.releaseLock();
  }
}

export function createConnectTokenHandler(dependencies: Dependencies) {
  return async (request: Request): Promise<Response> => {
    let user: AuthenticatedUser | null;
    try { user = await dependencies.authenticate(request); }
    catch { return json({ error: 'Authentication is temporarily unavailable.' }, 503); }
    if (!user) return json({ error: 'Authentication required.' }, 401);
    if (typeof user.id !== 'string' || !user.id.trim() || user.id.length > 160) {
      return json({ error: 'Invalid server session.' }, 401);
    }

    let body: Record<string, unknown>;
    try { body = await readBody(request); }
    catch (error) {
      return json({ error: error instanceof InvalidBody && error.status === 413 ? 'Request body is too large.' : 'Invalid JSON request.' }, error instanceof InvalidBody ? error.status : 400);
    }
    // Keep the optional field compatible with callers, without accepting impersonation.
    if (body.clientUserId !== undefined && body.clientUserId !== user.id) {
      return json({ error: 'clientUserId does not match the authenticated user.' }, 403);
    }
    let retryAfter: number;
    try { retryAfter = dependencies.limit(user.id); }
    catch { return json({ error: 'Token requests are temporarily unavailable.' }, 503); }
    if (retryAfter) return json({ error: 'Too many token requests.' }, 429, { 'Retry-After': String(retryAfter) });

    try {
      const token = await dependencies.client().createConnectToken(undefined, {
        clientUserId: user.id,
        avoidDuplicates: true,
      });
      if (!token.accessToken || typeof token.accessToken !== 'string') throw new Error('Invalid provider response.');
      return json({ accessToken: token.accessToken }, 200);
    } catch (error) {
      // Do not echo or log SDK errors: they can contain request/configuration details.
      return error instanceof MissingPluggyConfiguration
        ? json({ error: 'Connect Tokens are not configured on the server.' }, 503)
        : json({ error: 'Unable to create a Connect Token. Please try again later.' }, 502);
    }
  };
}
