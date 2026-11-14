import type { ClaimedItemEvent, FailureCode, ItemEvent, ItemObservation } from '../../server/lib/webhook-types';

type EventRow = {
  client_id: string;
  event_id: string;
  event: ItemEvent['event'];
  item_id: string;
  attempts: number;
};

const MAX_ATTEMPTS = 5;
const LEASE_MS = 120_000;
const events = new Set(['item/created', 'item/updated', 'item/error']);
const failureCodes = new Set<FailureCode>([
  'provider_unavailable', 'invalid_provider_response', 'provider_not_found', 'processing_failed',
]);
const statusPattern = /^[A-Z][A-Z0-9_]{0,79}$/;
const errorCodePattern = /^[A-Z][A-Z0-9_]{0,99}$/;
const isoDateTimePattern = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?(?:Z|[+-]\d{2}:\d{2})$/;

function validIdentifier(value: unknown): value is string {
  return typeof value === 'string' && value.length > 0 && value.length <= 256 && value.trim() === value;
}

function safeInteger(value: number, name: string, minimum = 0): number {
  if (!Number.isSafeInteger(value) || value < minimum) throw new RangeError(`Invalid ${name}`);
  return value;
}

/** Only lifecycle fields are retained; arbitrary provider objects and error text are discarded. */
function sanitizeObservation(itemId: string, observation: ItemObservation): ItemObservation | null {
  if (!observation || observation.id !== itemId
    || typeof observation.status !== 'string' || !statusPattern.test(observation.status)
    || (observation.executionStatus !== null && (typeof observation.executionStatus !== 'string'
      || !statusPattern.test(observation.executionStatus)))
    || (observation.errorCode !== null && (typeof observation.errorCode !== 'string'
      || !errorCodePattern.test(observation.errorCode)))
    || !Number.isSafeInteger(observation.observedAt) || observation.observedAt < 0) return null;

  let providerUpdatedAt: string | null = null;
  if (observation.providerUpdatedAt !== null) {
    if (typeof observation.providerUpdatedAt !== 'string'
      || !isoDateTimePattern.test(observation.providerUpdatedAt)
      || !Number.isFinite(Date.parse(observation.providerUpdatedAt))) return null;
    providerUpdatedAt = new Date(observation.providerUpdatedAt).toISOString();
  }

  return {
    id: itemId, status: observation.status, executionStatus: observation.executionStatus,
    errorCode: observation.errorCode, providerUpdatedAt, observedAt: observation.observedAt,
  };
}

/**
 * Client-scoped D1 inbox. D1 batch() supplies the transaction; no manual BEGIN is used.
 * Queue messages are only wake-up hints: the durable event and fenced lease live in D1.
 */
export class D1WebhookInbox {
  constructor(private readonly db: D1Database, private readonly now: () => number = Date.now) {}

  async enqueue(event: ItemEvent): Promise<'inserted' | 'duplicate' | 'conflict'> {
    if (!event || !validIdentifier(event.clientId) || !validIdentifier(event.eventId)
      || !validIdentifier(event.itemId) || !events.has(event.event)) throw new TypeError('Invalid item event');
    const time = this.time();
    // The read belongs to the same primary transaction as the insert, including with D1 read replication.
    const results = await this.db.batch([
      this.db.prepare(`
        INSERT INTO webhook_events (client_id, event_id, event, item_id, available_at, created_at, updated_at)
        VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (client_id, event_id) DO NOTHING
      `).bind(event.clientId, event.eventId, event.event, event.itemId, time, time, time),
      this.db.prepare(`
        SELECT event, item_id FROM webhook_events WHERE client_id = ? AND event_id = ?
      `).bind(event.clientId, event.eventId),
    ]);
    if (results[0].meta.changes === 1) return 'inserted';
    const existing = results[1].results[0] as { event: string; item_id: string } | undefined;
    if (!existing) throw new Error('Inbox event disappeared');
    return existing.event === event.event && existing.item_id === event.itemId ? 'duplicate' : 'conflict';
  }

  async claim(clientId: string, eventId: string): Promise<ClaimedItemEvent | null> {
    if (!validIdentifier(clientId) || !validIdentifier(eventId)) throw new TypeError('Invalid event key');
    const time = this.time();
    const leaseToken = crypto.randomUUID();
    const expires = safeInteger(time + LEASE_MS, 'lease expiration', 1);
    const results = await this.db.batch([
      ...this.recoveryStatements(clientId, time),
      this.db.prepare(`
        UPDATE webhook_events SET state = 'processing', attempts = attempts + 1,
          lease_token = ?, lease_expires_at = ?, failure_code = NULL, updated_at = ?
        WHERE client_id = ? AND event_id = ? AND state = 'pending' AND available_at <= ?
          AND attempts < ?
          AND NOT EXISTS (
            SELECT 1 FROM webhook_events AS active
            WHERE active.client_id = webhook_events.client_id AND active.item_id = webhook_events.item_id
              AND active.state = 'processing' AND active.lease_expires_at > ?
          )
        RETURNING client_id, event_id, event, item_id, attempts
      `).bind(leaseToken, expires, time, clientId, eventId, time, MAX_ATTEMPTS, time),
    ]);
    const row = results[2].results[0] as EventRow | undefined;
    return row ? {
      clientId: row.client_id, eventId: row.event_id, event: row.event,
      itemId: row.item_id, attempts: row.attempts, leaseToken,
    } : null;
  }

  async complete(job: ClaimedItemEvent, observation: ItemObservation): Promise<boolean> {
    const sanitized = sanitizeObservation(job.itemId, observation);
    if (!sanitized) return false;
    const time = this.time();
    const lease = this.leaseParameters(job, time);
    const results = await this.db.batch([
      this.db.prepare(`
        INSERT INTO item_observations (
          client_id, item_id, status, execution_status, error_code, provider_updated_at, observed_at
        ) SELECT ?, ?, ?, ?, ?, ?, ?
        WHERE EXISTS (SELECT 1 FROM webhook_events WHERE ${this.leasePredicate()})
        ON CONFLICT (client_id, item_id) DO UPDATE SET status = excluded.status,
          execution_status = excluded.execution_status, error_code = excluded.error_code,
          provider_updated_at = excluded.provider_updated_at, observed_at = excluded.observed_at
        WHERE (item_observations.provider_updated_at IS NULL
            AND (excluded.provider_updated_at IS NOT NULL OR excluded.observed_at >= item_observations.observed_at))
          OR (excluded.provider_updated_at IS NOT NULL AND item_observations.provider_updated_at IS NOT NULL
            AND (excluded.provider_updated_at > item_observations.provider_updated_at
              OR (excluded.provider_updated_at = item_observations.provider_updated_at
                AND excluded.observed_at >= item_observations.observed_at)))
      `).bind(job.clientId, sanitized.id, sanitized.status, sanitized.executionStatus,
        sanitized.errorCode, sanitized.providerUpdatedAt, sanitized.observedAt, ...lease),
      this.db.prepare(`
        UPDATE webhook_events SET state = 'completed', lease_token = NULL, lease_expires_at = NULL,
          failure_code = NULL, updated_at = ? WHERE ${this.leasePredicate()}
      `).bind(time, ...lease),
    ]);
    return results[1].meta.changes === 1;
  }

  async fail(job: ClaimedItemEvent, code: FailureCode, retryable: boolean): Promise<boolean> {
    if (!failureCodes.has(code)) throw new TypeError('Invalid failure code');
    const time = this.time();
    const retry = retryable && job.attempts < MAX_ATTEMPTS;
    const availableAt = retry ? safeInteger(time + 5_000 * 2 ** (job.attempts - 1), 'retry time') : time;
    const result = await this.db.prepare(`
      UPDATE webhook_events SET state = ?, available_at = ?, lease_token = NULL,
        lease_expires_at = NULL, failure_code = ?, updated_at = ? WHERE ${this.leasePredicate()}
    `).bind(retry ? 'pending' : 'dead', availableAt, code, time, ...this.leaseParameters(job, time)).run();
    return result.meta.changes === 1;
  }

  /** Recover expired leases and list durable work for a cron/queue wake-up. */
  async due(clientId: string, limit = 25): Promise<Array<{ clientId: string; eventId: string }>> {
    if (!validIdentifier(clientId)) throw new TypeError('Invalid client id');
    safeInteger(limit, 'due limit', 1);
    if (limit > 100) throw new RangeError('Invalid due limit');
    const time = this.time();
    const results = await this.db.batch([
      ...this.recoveryStatements(clientId, time),
      this.db.prepare(`
        SELECT candidate.client_id, candidate.event_id FROM webhook_events AS candidate
        WHERE candidate.client_id = ? AND candidate.state = 'pending' AND candidate.available_at <= ?
          AND candidate.attempts < ?
          AND NOT EXISTS (
            SELECT 1 FROM webhook_events AS active
            WHERE active.client_id = candidate.client_id AND active.item_id = candidate.item_id
              AND active.state = 'processing' AND active.lease_expires_at > ?
          )
        ORDER BY candidate.created_at, candidate.rowid LIMIT ?
      `).bind(clientId, time, MAX_ATTEMPTS, time, limit),
    ]);
    return (results[2].results as Array<{ client_id: string; event_id: string }>).map((row) => ({
      clientId: row.client_id, eventId: row.event_id,
    }));
  }

  private recoveryStatements(clientId: string, time: number): D1PreparedStatement[] {
    return [
      this.db.prepare(`
        UPDATE webhook_events SET state = CASE WHEN attempts >= ? THEN 'dead' ELSE 'pending' END,
          available_at = ?, lease_token = NULL, lease_expires_at = NULL,
          failure_code = 'processing_failed', updated_at = ?
        WHERE client_id = ? AND state = 'processing' AND lease_expires_at <= ?
      `).bind(MAX_ATTEMPTS, time, time, clientId, time),
      this.db.prepare(`
        UPDATE webhook_events SET state = 'dead', failure_code = 'processing_failed', updated_at = ?
        WHERE client_id = ? AND state = 'pending' AND attempts >= ?
      `).bind(time, clientId, MAX_ATTEMPTS),
    ];
  }

  private leasePredicate(): string {
    return `client_id = ? AND event_id = ? AND item_id = ? AND event = ?
      AND state = 'processing' AND lease_token = ? AND lease_expires_at > ? AND attempts = ?`;
  }

  private leaseParameters(job: ClaimedItemEvent, time: number): Array<string | number> {
    return [job.clientId, job.eventId, job.itemId, job.event, job.leaseToken, time, job.attempts];
  }

  private time(): number {
    return safeInteger(this.now(), 'clock');
  }
}
