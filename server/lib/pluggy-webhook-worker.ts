import type { ClaimedItemEvent, FailureCode, ItemObservation } from './webhook-types';

interface WorkerDependencies {
  inbox: {
    claim(clientId: string): ClaimedItemEvent | null;
    complete(job: ClaimedItemEvent, observation: ItemObservation): boolean;
    fail(job: ClaimedItemEvent, code: FailureCode, retryable: boolean): boolean;
  };
  client: { fetchItem(id: string): Promise<unknown> };
  clientId: string;
  now?: () => number;
  timeoutMs?: number;
}
class ProcessingFailure extends Error {
  constructor(readonly code: FailureCode, readonly retryable = true) {
    super('Webhook processing failed.');
  }
}

function token(value: unknown, maximum = 80): string {
  if (typeof value !== 'string' || value.length > maximum || !/^[A-Z][A-Z0-9_]*$/.test(value)) {
    throw new ProcessingFailure('invalid_provider_response');
  }
  return value;
}

function observation(value: unknown, job: ClaimedItemEvent, now: number): ItemObservation {
  if (!value || typeof value !== 'object') throw new ProcessingFailure('invalid_provider_response');
  const item = value as Record<string, unknown>;
  if (typeof item.id !== 'string' || item.id.toLowerCase() !== job.itemId.toLowerCase()) {
    throw new ProcessingFailure('invalid_provider_response');
  }
  let providerUpdatedAt: string | null = null;
  if (item.updatedAt !== undefined && item.updatedAt !== null) {
    if (!(item.updatedAt instanceof Date) && typeof item.updatedAt !== 'string') {
      throw new ProcessingFailure('invalid_provider_response');
    }
    if (typeof item.updatedAt === 'string'
      && !/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?(?:Z|[+-]\d{2}:\d{2})$/.test(item.updatedAt)) {
      throw new ProcessingFailure('invalid_provider_response');
    }
    const date = new Date(item.updatedAt);
    if (!Number.isFinite(date.getTime())) throw new ProcessingFailure('invalid_provider_response');
    providerUpdatedAt = date.toISOString();
  }
  let errorCode: string | null = null;
  if (item.error !== undefined && item.error !== null) {
    if (typeof item.error !== 'object' || !('code' in item.error)) throw new ProcessingFailure('invalid_provider_response');
    errorCode = token(item.error.code, 100);
  }
  return {
    id: job.itemId,
    status: token(item.status),
    executionStatus: item.executionStatus == null ? null : token(item.executionStatus),
    errorCode,
    providerUpdatedAt,
    observedAt: now,
  };
}

async function refreshItem(job: ClaimedItemEvent, dependencies: WorkerDependencies): Promise<ItemObservation> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  const deadline = new Promise<never>((_, reject) => {
    timer = setTimeout(() => reject(new ProcessingFailure('provider_unavailable')), dependencies.timeoutMs ?? 20_000);
  });
  try {
    const current = await Promise.race([dependencies.client.fetchItem(job.itemId), deadline]);
    return observation(current, job, (dependencies.now ?? Date.now)());
  } finally { clearTimeout(timer); }
}

// Treat all three notifications as signals to read authoritative current state.
// In particular, an Item's business error is not a failure of the queue worker.
export const handleItemCreated = refreshItem;
export const handleItemUpdated = refreshItem;
export const handleItemError = refreshItem;

export async function processOneWebhook(dependencies: WorkerDependencies): Promise<'idle' | 'completed' | 'failed' | 'lease-lost'> {
  const job = dependencies.inbox.claim(dependencies.clientId);
  if (!job) return 'idle';
  let current: ItemObservation;
  try {
    switch (job.event) {
      case 'item/created': current = await handleItemCreated(job, dependencies); break;
      case 'item/updated': current = await handleItemUpdated(job, dependencies); break;
      case 'item/error': current = await handleItemError(job, dependencies); break;
    }
  } catch (error) {
    const status = error && typeof error === 'object'
      ? (error as { response?: { statusCode?: number }; statusCode?: number }).response?.statusCode
        ?? (error as { statusCode?: number }).statusCode
      : undefined;
    const failure = error instanceof ProcessingFailure ? error
      : status === 404 ? new ProcessingFailure('provider_not_found', false)
        : new ProcessingFailure('provider_unavailable');
    return dependencies.inbox.fail(job, failure.code, failure.retryable) ? 'failed' : 'lease-lost';
  }
  // This transaction is outside the provider-error catch. If storage fails, do
  // not misclassify it or erase the lease; recovery can refetch safely later.
  return dependencies.inbox.complete(job, current) ? 'completed' : 'lease-lost';
}
