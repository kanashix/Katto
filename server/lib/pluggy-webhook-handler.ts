import 'server-only';
import { createHash, timingSafeEqual } from 'node:crypto';
import { UUID, type WebhookConfiguration } from './webhook-config';
import { ITEM_EVENTS, type ItemEvent, type ItemEventName } from './webhook-types';

export const WEBHOOK_SECRET_HEADER = 'x-pluggy-webhook-secret';
const MAX_BYTES = 64 * 1024;
const json = (body: object, status: number) => Response.json(body, {
  status,
  headers: { 'Cache-Control': 'no-store', ...(status === 503 ? { 'Retry-After': '60' } : {}) },
});
type Dependencies = {
  configuration: () => WebhookConfiguration;
  inbox: (configuration: WebhookConfiguration) => { enqueue: (event: ItemEvent) => 'inserted' | 'duplicate' | 'conflict' };
  bodyTimeoutMs?: number;
};
class BodyError extends Error {
  constructor(readonly status: number) { super('Invalid webhook body.'); }
}

function matchesSecret(provided: string | null, configuration: WebhookConfiguration): boolean {
  if (!provided || provided.length > 256) return false;
  const digest = (value: string) => createHash('sha256').update(value).digest();
  const actual = digest(provided);
  let matched = Number(timingSafeEqual(actual, digest(configuration.secret)));
  if (configuration.previousSecret) matched |= Number(timingSafeEqual(actual, digest(configuration.previousSecret)));
  return Boolean(matched);
}

async function readBody(request: Request, timeoutMs: number): Promise<Record<string, unknown>> {
  if (request.headers.get('content-type')?.split(';')[0].trim().toLowerCase() !== 'application/json') throw new BodyError(415);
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
    const decoder = new TextDecoder('utf-8', { fatal: true });
    let bytes = 0;
    let text = '';
    while (true) {
      const part = await reader.read();
      if (part.done) break;
      bytes += part.value.byteLength;
      if (bytes > MAX_BYTES) {
        void reader.cancel().catch(() => {});
        throw new BodyError(413);
      }
      text += decoder.decode(part.value, { stream: true });
    }
    text += decoder.decode();
    const parsed: unknown = JSON.parse(text);
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) throw new BodyError(400);
    return parsed as Record<string, unknown>;
  };
  try { return await Promise.race([consume(), deadline]); }
  catch (error) { throw error instanceof BodyError ? error : new BodyError(400); }
  finally { clearTimeout(timer); }
}

/** Validate and commit a signal only. Never call the provider or a worker here. */
export function createPluggyWebhookHandler(dependencies: Dependencies) {
  return async (request: Request): Promise<Response> => {
    let configuration: WebhookConfiguration;
    try { configuration = dependencies.configuration(); }
    catch { return json({ error: 'Webhook is not configured.' }, 503); }
    if (!matchesSecret(request.headers.get(WEBHOOK_SECRET_HEADER), configuration)) {
      return json({ error: 'Invalid webhook authentication.' }, 401);
    }
    let body: Record<string, unknown>;
    try { body = await readBody(request, dependencies.bodyTimeoutMs ?? 2_000); }
    catch (error) {
      return json({ error: 'Invalid webhook request.' }, error instanceof BodyError ? error.status : 400);
    }
    if (typeof body.clientId !== 'string' || !UUID.test(body.clientId)
      || typeof body.eventId !== 'string' || !UUID.test(body.eventId)
      || typeof body.event !== 'string' || !/^[a-z_]+\/[a-z_]+$/.test(body.event) || body.event.length > 100) {
      return json({ error: 'Invalid webhook event.' }, 400);
    }
    if (body.clientId.toLowerCase() !== configuration.clientId) {
      return json({ error: 'Webhook application does not match.' }, 403);
    }
    if (!(ITEM_EVENTS as readonly string[]).includes(body.event)) return json({ received: true, ignored: true }, 200);
    if (typeof body.itemId !== 'string' || !UUID.test(body.itemId)) return json({ error: 'Invalid webhook Item.' }, 400);
    const event: ItemEvent = {
      clientId: configuration.clientId,
      eventId: body.eventId.toLowerCase(),
      event: body.event as ItemEventName,
      itemId: body.itemId.toLowerCase(),
    };
    try {
      const result = dependencies.inbox(configuration).enqueue(event);
      if (result === 'conflict') return json({ error: 'Conflicting webhook event.' }, 400);
      return json({ received: true }, result === 'inserted' ? 202 : 200);
    } catch {
      // Acknowledge only after durable commit. Let Pluggy retry storage failures.
      return json({ error: 'Webhook storage is temporarily unavailable.' }, 503);
    }
  };
}
