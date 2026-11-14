import type { ItemEvent, ItemEventName } from '../../server/lib/webhook-types';
import type { Env, Signal } from './types';

// Keep runtime data native ESM; shared server imports here are erased types.
const ITEM_EVENTS: readonly ItemEventName[] = ['item/created', 'item/updated', 'item/error'];
export const WEBHOOK_SECRET_HEADER = 'x-pluggy-webhook-secret';
const WEBHOOK_PATH = '/api/webhooks/pluggy';
const MAX_BYTES = 64 * 1024;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

interface Dependencies {
  inbox(env: Env): { enqueue(event: ItemEvent): Promise<'inserted' | 'duplicate' | 'conflict'> };
  schedule(env: Env, signal: Signal): Promise<void>;
  bodyTimeoutMs?: number;
  commitTimeoutMs?: number;
}
interface Context { waitUntil(promise: Promise<unknown>): void }
interface Configuration { clientId: string; secret: string; previousSecret?: string }

function json(body: object, status: number, extraHeaders: Record<string, string> = {}): Response {
  return Response.json(body, {
    status,
    headers: { 'Cache-Control': 'no-store', ...(status === 503 ? { 'Retry-After': '60' } : {}), ...extraHeaders },
  });
}

function validSecret(value: unknown): value is string {
  return typeof value === 'string' && value.length >= 32 && value.length <= 256 && value.trim() === value;
}

function configuration(env: Env): Configuration {
  const clientId = typeof env.CLIENT_ID === 'string' ? env.CLIENT_ID.trim() : '';
  if (!env.DB || !env.EVENTS || !UUID.test(clientId)
    || typeof env.CLIENT_SECRET !== 'string' || !env.CLIENT_SECRET.trim()
    || !validSecret(env.PLUGGY_WEBHOOK_SECRET)
    || (env.PLUGGY_WEBHOOK_PREVIOUS_SECRET !== undefined && !validSecret(env.PLUGGY_WEBHOOK_PREVIOUS_SECRET))) {
    throw new Error('Webhook configuration is unavailable.');
  }
  return {
    clientId: clientId.toLowerCase(), secret: env.PLUGGY_WEBHOOK_SECRET,
    previousSecret: env.PLUGGY_WEBHOOK_PREVIOUS_SECRET,
  };
}

async function matchesSecret(provided: string | null, config: Configuration): Promise<boolean> {
  if (!provided || provided.length > 256) return false;
  const encoder = new TextEncoder();
  const digest = (value: string) => crypto.subtle.digest('SHA-256', encoder.encode(value));
  const hashes = await Promise.all([
    digest(provided), digest(config.secret), digest(config.previousSecret ?? config.secret),
  ]);
  const [actual, current, previous] = hashes.map((hash) => new Uint8Array(hash));
  let currentDifference = 0;
  let previousDifference = 0;
  // Compare both fixed-length digests in full, including during secret rotation.
  for (let index = 0; index < 32; index += 1) {
    currentDifference |= actual[index] ^ current[index];
    previousDifference |= actual[index] ^ previous[index];
  }
  return currentDifference === 0 || previousDifference === 0;
}

class BodyError extends Error {
  constructor(readonly status: number) { super('Invalid webhook request.'); }
}

async function readBody(request: Request, timeoutMs: number): Promise<Record<string, unknown>> {
  if (request.headers.get('content-type')?.split(';')[0].trim().toLowerCase() !== 'application/json') {
    throw new BodyError(415);
  }
  if (Number(request.headers.get('content-length')) > MAX_BYTES) throw new BodyError(413);
  if (!request.body) throw new BodyError(400);
  const reader = request.body.getReader();
  let timer: ReturnType<typeof setTimeout> | undefined;
  const deadline = new Promise<never>((_, reject) => {
    timer = setTimeout(() => {
      reject(new BodyError(408));
      void reader.cancel().catch(() => {});
    }, timeoutMs);
  });
  const consume = async () => {
    const decoder = new TextDecoder('utf-8', { fatal: true, ignoreBOM: false });
    let bytes = 0;
    let text = '';
    while (true) {
      const part = await reader.read();
      if (part.done) break;
      bytes += part.value.byteLength;
      if (bytes > MAX_BYTES) throw new BodyError(413);
      text += decoder.decode(part.value, { stream: true });
    }
    text += decoder.decode();
    const parsed: unknown = JSON.parse(text);
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) throw new BodyError(400);
    return parsed as Record<string, unknown>;
  };
  try { return await Promise.race([consume(), deadline]); }
  catch (error) {
    void reader.cancel().catch(() => {});
    throw error instanceof BodyError ? error : new BodyError(400);
  } finally { clearTimeout(timer); }
}

async function commitWithin<T>(commit: () => Promise<T>, timeoutMs: number): Promise<T> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  const deadline = new Promise<never>((_, reject) => {
    timer = setTimeout(() => reject(new Error('Webhook storage deadline exceeded.')), timeoutMs);
  });
  try { return await Promise.race([Promise.resolve().then(commit), deadline]); }
  finally { clearTimeout(timer); }
}

/** Commit immutable signals before acknowledging. Queue messages only wake durable D1 work. */
export function createCloudReceiver(dependencies: Dependencies) {
  return async (request: Request, env: Env, ctx: Context): Promise<Response> => {
    const url = new URL(request.url);
    if (url.pathname !== WEBHOOK_PATH || url.search) return json({ error: 'Not found.' }, 404);
    if (request.method !== 'POST') return json({ error: 'Method not allowed.' }, 405, { Allow: 'POST' });

    let config: Configuration;
    try {
      config = configuration(env);
      if (!await matchesSecret(request.headers.get(WEBHOOK_SECRET_HEADER), config)) {
        return json({ error: 'Invalid webhook authentication.' }, 401);
      }
    } catch { return json({ error: 'Webhook is not configured.' }, 503); }

    let body: Record<string, unknown>;
    try { body = await readBody(request, dependencies.bodyTimeoutMs ?? 1_500); }
    catch (error) {
      return json({ error: 'Invalid webhook request.' }, error instanceof BodyError ? error.status : 400);
    }
    if (typeof body.clientId !== 'string' || !UUID.test(body.clientId)
      || typeof body.eventId !== 'string' || !UUID.test(body.eventId)
      || typeof body.event !== 'string' || body.event.length > 100 || !/^[a-z_]+\/[a-z_]+$/.test(body.event)) {
      return json({ error: 'Invalid webhook event.' }, 400);
    }
    if (body.clientId.toLowerCase() !== config.clientId) return json({ error: 'Webhook application does not match.' }, 403);
    if (!(ITEM_EVENTS as readonly string[]).includes(body.event)) return json({ received: true, ignored: true }, 200);
    if (typeof body.itemId !== 'string' || !UUID.test(body.itemId)) return json({ error: 'Invalid webhook Item.' }, 400);
    const event: ItemEvent = {
      clientId: config.clientId, eventId: body.eventId.toLowerCase(),
      event: body.event as ItemEventName, itemId: body.itemId.toLowerCase(),
    };

    let result: 'inserted' | 'duplicate' | 'conflict';
    try {
      result = await commitWithin(() => dependencies.inbox(env).enqueue(event), dependencies.commitTimeoutMs ?? 2_000);
    } catch {
      // D1 cannot cancel an in-flight commit. Dedupe and Cron recovery cover a late commit.
      return json({ error: 'Webhook storage is temporarily unavailable.' }, 503);
    }
    if (result === 'conflict') return json({ error: 'Conflicting webhook event.' }, 400);
    if (result === 'inserted') {
      try {
        ctx.waitUntil(Promise.resolve().then(() => dependencies.schedule(env, {
          clientId: event.clientId, eventId: event.eventId,
        })).catch(() => {}));
      } catch {
        // The durable commit is enough to ACK: Cron recovers a failed Queue wake-up.
      }
    }
    return json({ received: true }, result === 'inserted' ? 202 : 200);
  };
}
