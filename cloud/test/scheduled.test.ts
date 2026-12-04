import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { URL as NodeURL } from 'node:url';
import type { ItemEvent } from '../../server/lib/webhook-types';
import app from '../src/index';
import { D1WebhookInbox } from '../src/inbox';
import type { Env } from '../src/types';
import { createD1Fixture } from './d1-fixture';

const CLIENT_ID = '11111111-1111-4111-8111-111111111111';
const EVENT: ItemEvent = {
  clientId: CLIENT_ID,
  eventId: '22222222-2222-4222-8222-222222222222',
  event: 'item/updated',
  itemId: '33333333-3333-4333-8333-333333333333',
};

test('scheduled Queue recovery failure does not block disconnect recovery or either cleanup', async (t) => {
  const fixture = createD1Fixture(t);
  fixture.sqlite.exec(readFileSync(new NodeURL('../migrations/0003_email_login.sql', import.meta.url), 'utf8'));
  const statements: string[] = [];
  const db = new Proxy(fixture.db, {
    get(target, property, receiver) {
      if (property === 'prepare') {
        return (query: string) => {
          statements.push(query);
          return target.prepare(query);
        };
      }
      return Reflect.get(target, property, receiver);
    },
  });
  await new D1WebhookInbox(db).enqueue(EVENT);

  const queue = {
    async send() {},
    async sendBatch() { throw new Error('provider secret must not escape scheduled diagnostics'); },
  } as unknown as Queue<{ clientId: string; eventId: string }>;
  const env = {
    DB: db,
    EVENTS: queue,
    CLIENT_ID,
    CLIENT_SECRET: 'synthetic-server-secret',
    PLUGGY_WEBHOOK_SECRET: 'synthetic-webhook-secret',
  } as Env;

  await assert.rejects(
    app.scheduled({} as ScheduledController, env),
    (error: unknown) => {
      assert(error instanceof Error);
      assert.equal(error.message, 'Scheduled maintenance failed: webhook_recovery.');
      assert.equal(error.message.includes('provider secret'), false);
      return true;
    },
  );

  assert(statements.some((query) => query.includes('SELECT id,owner_id,provider_user_id FROM app_connections')),
    'disconnect recovery should run after Queue recovery fails');
  assert(statements.some((query) => query.includes('DELETE FROM app_pair_codes')),
    'Open Finance cleanup should run after Queue recovery fails');
  assert(statements.some((query) => query.includes('DELETE FROM app_email_login_sessions')),
    'email login cleanup should run after Queue recovery fails');
  assert.equal(fixture.row('SELECT state FROM webhook_events WHERE event_id=?', EVENT.eventId)?.state, 'pending',
    'a failed send must leave its durable event pending for the next scheduled retry');
});
