import { randomUUID } from 'node:crypto';
import { chmodSync, closeSync, constants, lstatSync, mkdirSync, openSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import type { ClaimedItemEvent, FailureCode, ItemEvent, ItemObservation } from './webhook-types';

type InboxOptions = {
  now?: () => number;
  leaseMs?: number;
  maxAttempts?: number;
  busyTimeoutMs?: number;
};

type EventRow = {
  client_id: string;
  event_id: string;
  event: ItemEvent['event'];
  item_id: string;
  attempts: number;
};

type ObservationRow = {
  item_id: string;
  status: string;
  execution_status: string | null;
  error_code: string | null;
  provider_updated_at: string | null;
  observed_at: number;
};

const events = new Set(['item/created', 'item/updated', 'item/error']);
const failureCodes = new Set<FailureCode>([
  'provider_unavailable', 'invalid_provider_response', 'provider_not_found', 'processing_failed',
]);
const statusPattern = /^[A-Z][A-Z0-9_]{0,79}$/;
const errorCodePattern = /^[A-Z][A-Z0-9_]{0,99}$/;
const isoDateTimePattern = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?(?:Z|[+-]\d{2}:\d{2})$/;

function integerOption(value: number, name: string, minimum: number): number {
  if (!Number.isSafeInteger(value) || value < minimum) throw new RangeError(`Invalid ${name}`);
  return value;
}

function validIdentifier(value: unknown): value is string {
  return typeof value === 'string' && value.length > 0 && value.length <= 256 && value.trim() === value;
}

/** Rebuild the projection explicitly: no raw provider object or arbitrary error text is retained. */
function sanitizeObservation(itemId: string, observation: ItemObservation): ItemObservation | null {
  if (!observation || observation.id !== itemId || !statusPattern.test(observation.status)
    || (observation.executionStatus !== null && !statusPattern.test(observation.executionStatus))
    || (observation.errorCode !== null && !errorCodePattern.test(observation.errorCode))
    || !Number.isSafeInteger(observation.observedAt) || observation.observedAt < 0) return null;

  let providerUpdatedAt: string | null = null;
  if (observation.providerUpdatedAt !== null) {
    if (typeof observation.providerUpdatedAt !== 'string'
      || !isoDateTimePattern.test(observation.providerUpdatedAt)
      || !Number.isFinite(Date.parse(observation.providerUpdatedAt))) return null;
    providerUpdatedAt = new Date(observation.providerUpdatedAt).toISOString();
  }

  return {
    id: itemId,
    status: observation.status,
    executionStatus: observation.executionStatus,
    errorCode: observation.errorCode,
    providerUpdatedAt,
    observedAt: observation.observedAt,
  };
}

/** Durable, client-scoped inbox. Every worker must use the same SQLite database file. */
export class SqliteWebhookInbox {
  private readonly db: DatabaseSync;
  private readonly now: () => number;
  private readonly leaseMs: number;
  private readonly maxAttempts: number;
  private closed = false;

  constructor(path: string, options: InboxOptions = {}) {
    this.now = options.now ?? Date.now;
    this.leaseMs = integerOption(options.leaseMs ?? 120_000, 'leaseMs', 1);
    this.maxAttempts = integerOption(options.maxAttempts ?? 5, 'maxAttempts', 1);
    const timeout = integerOption(options.busyTimeoutMs ?? 250, 'busyTimeoutMs', 0);

    if (path !== ':memory:') {
      path = resolve(path);
      // mkdir's mode applies only to newly created directories; existing user directories are untouched.
      mkdirSync(dirname(path), { recursive: true, mode: 0o700 });
      try {
        closeSync(openSync(path, constants.O_CREAT | constants.O_EXCL | constants.O_WRONLY, 0o600));
      } catch (error) {
        if ((error as NodeJS.ErrnoException).code !== 'EEXIST') throw error;
      }
      if (!lstatSync(path).isFile()) throw new Error('Inbox path must be a regular file');
      chmodSync(path, 0o600);
    }

    this.db = new DatabaseSync(path, { timeout });
    try {
      this.db.exec(`
        PRAGMA journal_mode = WAL;
        PRAGMA synchronous = FULL;
        CREATE TABLE IF NOT EXISTS webhook_events (
          client_id TEXT NOT NULL,
          event_id TEXT NOT NULL,
          event TEXT NOT NULL CHECK (event IN ('item/created', 'item/updated', 'item/error')),
          item_id TEXT NOT NULL,
          state TEXT NOT NULL DEFAULT 'pending' CHECK (state IN ('pending', 'processing', 'completed', 'dead')),
          attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
          available_at INTEGER NOT NULL,
          lease_token TEXT,
          lease_expires_at INTEGER,
          failure_code TEXT CHECK (failure_code IS NULL OR failure_code IN (
            'provider_unavailable', 'invalid_provider_response', 'provider_not_found', 'processing_failed'
          )),
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          PRIMARY KEY (client_id, event_id),
          CHECK ((state = 'processing' AND lease_token IS NOT NULL AND lease_expires_at IS NOT NULL)
            OR (state <> 'processing' AND lease_token IS NULL AND lease_expires_at IS NULL))
        );
        CREATE INDEX IF NOT EXISTS webhook_claimable
          ON webhook_events (client_id, state, available_at, created_at);
        CREATE INDEX IF NOT EXISTS webhook_item_leases
          ON webhook_events (client_id, item_id, state, lease_expires_at);
        CREATE TABLE IF NOT EXISTS item_observations (
          client_id TEXT NOT NULL,
          item_id TEXT NOT NULL,
          status TEXT NOT NULL,
          execution_status TEXT,
          error_code TEXT,
          provider_updated_at TEXT,
          observed_at INTEGER NOT NULL,
          PRIMARY KEY (client_id, item_id)
        );
      `);
    } catch (error) {
      this.db.close();
      throw error;
    }
  }

  enqueue(event: ItemEvent): 'inserted' | 'duplicate' | 'conflict' {
    if (!validIdentifier(event.clientId) || !validIdentifier(event.eventId)
      || !validIdentifier(event.itemId) || !events.has(event.event)) throw new TypeError('Invalid item event');
    const time = this.time();
    const result = this.db.prepare(`
      INSERT INTO webhook_events (client_id, event_id, event, item_id, available_at, created_at, updated_at)
      VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (client_id, event_id) DO NOTHING
    `).run(event.clientId, event.eventId, event.event, event.itemId, time, time, time);
    if (result.changes === 1) return 'inserted';
    const existing = this.db.prepare(`
      SELECT event, item_id FROM webhook_events WHERE client_id = ? AND event_id = ?
    `).get(event.clientId, event.eventId) as { event: string; item_id: string };
    return existing.event === event.event && existing.item_id === event.itemId ? 'duplicate' : 'conflict';
  }

  claim(clientId: string): ClaimedItemEvent | null {
    return this.transaction(() => {
      const time = this.time();
      this.db.prepare(`
        UPDATE webhook_events SET state = CASE WHEN attempts >= ? THEN 'dead' ELSE 'pending' END,
          available_at = ?, lease_token = NULL, lease_expires_at = NULL,
          failure_code = 'processing_failed', updated_at = ?
        WHERE client_id = ? AND state = 'processing' AND lease_expires_at <= ?
      `).run(this.maxAttempts, time, time, clientId, time);
      this.db.prepare(`
        UPDATE webhook_events SET state = 'dead', failure_code = 'processing_failed', updated_at = ?
        WHERE client_id = ? AND state = 'pending' AND attempts >= ?
      `).run(time, clientId, this.maxAttempts);
      const row = this.db.prepare(`
        SELECT candidate.client_id, candidate.event_id, candidate.event, candidate.item_id, candidate.attempts
        FROM webhook_events AS candidate
        WHERE candidate.client_id = ? AND candidate.state = 'pending' AND candidate.available_at <= ?
          AND candidate.attempts < ?
          AND NOT EXISTS (
            SELECT 1 FROM webhook_events AS active
            WHERE active.client_id = candidate.client_id AND active.item_id = candidate.item_id
              AND active.state = 'processing' AND active.lease_expires_at > ?
          )
        ORDER BY candidate.created_at, candidate.rowid LIMIT 1
      `).get(clientId, time, this.maxAttempts, time) as EventRow | undefined;
      if (!row) return null;
      const leaseToken = randomUUID();
      const expires = integerOption(time + this.leaseMs, 'lease expiration', 1);
      this.db.prepare(`
        UPDATE webhook_events SET state = 'processing', attempts = attempts + 1,
          lease_token = ?, lease_expires_at = ?, failure_code = NULL, updated_at = ?
        WHERE client_id = ? AND event_id = ? AND state = 'pending'
      `).run(leaseToken, expires, time, row.client_id, row.event_id);
      return {
        clientId: row.client_id, eventId: row.event_id, event: row.event, itemId: row.item_id,
        attempts: row.attempts + 1, leaseToken,
      };
    });
  }

  complete(job: ClaimedItemEvent, observation: ItemObservation): boolean {
    const sanitized = sanitizeObservation(job.itemId, observation);
    if (!sanitized) return false;
    return this.transaction(() => {
      const time = this.time();
      if (!this.ownsLease(job, time)) return false;
      this.db.prepare(`
        INSERT INTO item_observations (
          client_id, item_id, status, execution_status, error_code, provider_updated_at, observed_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT (client_id, item_id) DO UPDATE SET status = excluded.status,
          execution_status = excluded.execution_status, error_code = excluded.error_code,
          provider_updated_at = excluded.provider_updated_at, observed_at = excluded.observed_at
        WHERE (item_observations.provider_updated_at IS NULL
            AND (excluded.provider_updated_at IS NOT NULL OR excluded.observed_at >= item_observations.observed_at))
          OR (excluded.provider_updated_at IS NOT NULL AND item_observations.provider_updated_at IS NOT NULL
            AND (excluded.provider_updated_at > item_observations.provider_updated_at
              OR (excluded.provider_updated_at = item_observations.provider_updated_at
                AND excluded.observed_at >= item_observations.observed_at)))
      `).run(job.clientId, sanitized.id, sanitized.status, sanitized.executionStatus,
        sanitized.errorCode, sanitized.providerUpdatedAt, sanitized.observedAt);
      this.db.prepare(`
        UPDATE webhook_events SET state = 'completed', lease_token = NULL, lease_expires_at = NULL,
          failure_code = NULL, updated_at = ? WHERE client_id = ? AND event_id = ?
      `).run(time, job.clientId, job.eventId);
      return true;
    });
  }

  fail(job: ClaimedItemEvent, code: FailureCode, retryable: boolean): boolean {
    if (!failureCodes.has(code)) throw new TypeError('Invalid failure code');
    return this.transaction(() => {
      const time = this.time();
      if (!this.ownsLease(job, time)) return false;
      const retry = retryable && job.attempts < this.maxAttempts;
      const backoff = Math.min(300_000, 5_000 * 2 ** Math.min(job.attempts - 1, 16));
      this.db.prepare(`
        UPDATE webhook_events SET state = ?, available_at = ?, lease_token = NULL,
          lease_expires_at = NULL, failure_code = ?, updated_at = ?
        WHERE client_id = ? AND event_id = ?
      `).run(retry ? 'pending' : 'dead', retry ? time + backoff : time,
        code, time, job.clientId, job.eventId);
      return true;
    });
  }

  /** Explicit operator action; redelivery through enqueue never revives exhausted events. */
  retryDead(clientId: string, eventId: string): boolean {
    const time = this.time();
    return this.db.prepare(`
      UPDATE webhook_events SET state = 'pending', attempts = 0, available_at = ?, lease_token = NULL,
        lease_expires_at = NULL, failure_code = NULL, updated_at = ?
      WHERE client_id = ? AND event_id = ? AND state = 'dead'
    `).run(time, time, clientId, eventId).changes === 1;
  }

  stats(clientId: string): { pending: number; processing: number; completed: number; dead: number } {
    const stats = { pending: 0, processing: 0, completed: 0, dead: 0 };
    const rows = this.db.prepare(`
      SELECT state, COUNT(*) AS count FROM webhook_events WHERE client_id = ? GROUP BY state
    `).all(clientId) as { state: keyof typeof stats; count: number }[];
    for (const row of rows) stats[row.state] = row.count;
    return stats;
  }

  getObservation(clientId: string, itemId: string): ItemObservation | null {
    const row = this.db.prepare(`
      SELECT item_id, status, execution_status, error_code, provider_updated_at, observed_at
      FROM item_observations WHERE client_id = ? AND item_id = ?
    `).get(clientId, itemId) as ObservationRow | undefined;
    return row ? {
      id: row.item_id, status: row.status, executionStatus: row.execution_status,
      errorCode: row.error_code, providerUpdatedAt: row.provider_updated_at, observedAt: row.observed_at,
    } : null;
  }

  close(): void {
    if (!this.closed) {
      this.db.close();
      this.closed = true;
    }
  }

  private time(): number {
    return integerOption(this.now(), 'clock', 0);
  }

  private ownsLease(job: ClaimedItemEvent, time: number): boolean {
    return this.db.prepare(`
      SELECT 1 FROM webhook_events WHERE client_id = ? AND event_id = ? AND item_id = ? AND event = ?
        AND state = 'processing' AND lease_token = ? AND lease_expires_at > ? AND attempts = ?
    `).get(job.clientId, job.eventId, job.itemId, job.event, job.leaseToken, time, job.attempts) !== undefined;
  }

  private transaction<T>(action: () => T): T {
    this.db.exec('BEGIN IMMEDIATE');
    try {
      const result = action();
      this.db.exec('COMMIT');
      return result;
    } catch (error) {
      this.db.exec('ROLLBACK');
      throw error;
    }
  }
}
