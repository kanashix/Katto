import type { ClaimedItemEvent, FailureCode, ItemObservation } from '../../server/lib/webhook-types';
import { timestamp as normalizeTimestamp } from './bank-normalizers';
import { ProviderError } from './provider';

export interface WebhookSignal { clientId: string; eventId: string }

export interface WebhookProcessorInbox {
  claim(clientId: string, eventId: string): Promise<ClaimedItemEvent | null>;
  complete(job: ClaimedItemEvent, observation: ItemObservation): Promise<boolean>;
  fail(job: ClaimedItemEvent, code: FailureCode, retryable: boolean): Promise<boolean>;
}

export interface PluggyReader { fetchItem(id: string): Promise<unknown> }

export interface ProcessingResult {
  state: 'idle' | 'completed' | 'retry' | 'dead' | 'lease-lost';
  delaySeconds?: number;
}

function invalid(): never { throw new ProviderError('invalid_provider_response', true); }

function token(value: unknown, maximum = 80): string {
  if (typeof value !== 'string' || value.length > maximum || !/^[A-Z]/.test(value) || /[^A-Z0-9_]/.test(value)) return invalid();
  return value;
}

function timestamp(value: unknown): string | null {
  if (value == null) return null;
  if (value instanceof Date) {
    if (!Number.isFinite(value.getTime())) return invalid();
    return value.toISOString();
  }
  try { return normalizeTimestamp(value); }
  catch { return invalid(); }
}

function observation(value: unknown, job: ClaimedItemEvent, observedAt: number): ItemObservation {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return invalid();
  const item = value as Record<string, unknown>;
  if (typeof item.id !== 'string' || item.id.toLowerCase() !== job.itemId.toLowerCase()) return invalid();
  let errorCode: string | null = null;
  if (item.error != null) {
    if (typeof item.error !== 'object' || Array.isArray(item.error)) return invalid();
    errorCode = token((item.error as Record<string, unknown>).code, 100);
  }
  return {
    id: job.itemId,
    status: token(item.status),
    executionStatus: item.executionStatus == null ? null : token(item.executionStatus),
    errorCode,
    providerUpdatedAt: timestamp(item.updatedAt),
    observedAt,
  };
}

/** Every lifecycle notification asks Pluggy for the same authoritative Item. */
export async function processWebhookSignal(
  signal: WebhookSignal,
  inbox: WebhookProcessorInbox,
  client: PluggyReader,
  now: () => number = Date.now,
  observe?: (item: unknown) => Promise<void>,
): Promise<ProcessingResult> {
  const job = await inbox.claim(signal.clientId, signal.eventId);
  if (!job) return { state: 'idle' };
  let current: ItemObservation;
  let fetched: unknown;
  try {
    fetched = await client.fetchItem(job.itemId);
    current = observation(fetched, job, now());
  } catch (error) {
    const failure = error instanceof ProviderError ? error : new ProviderError('provider_unavailable', true);
    // Storage exceptions deliberately escape to the Queue consumer; they must
    // never be mistaken for provider errors or hide a failed durable write.
    if (!await inbox.fail(job, failure.code, failure.retryable)) return { state: 'lease-lost' };
    if (!failure.retryable || job.attempts >= 5) return { state: 'dead' };
    return { state: 'retry', delaySeconds: Math.min(300, 5 * 2 ** Math.max(0, job.attempts - 1)) };
  }
  // Association uses the authoritative Item and may fail durably before ACK.
  // Keep storage failures outside the provider-error catch and recover by lease.
  if (observe) await observe(fetched);
  return { state: await inbox.complete(job, current) ? 'completed' : 'lease-lost' };
}
