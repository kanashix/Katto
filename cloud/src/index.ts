import { D1WebhookInbox } from './inbox';
import { createCloudReceiver } from './receiver';
import { createPluggyReader } from './provider';
import { processWebhookSignal } from './processor';
import type { Env, Signal } from './types';

let reader: { clientId: string; secret: string; value: ReturnType<typeof createPluggyReader> } | undefined;
function provider(env: Env) {
  if (!env.CLIENT_ID || !env.CLIENT_SECRET) throw new Error('Missing provider configuration.');
  if (!reader || reader.clientId !== env.CLIENT_ID || reader.secret !== env.CLIENT_SECRET) {
    reader = { clientId: env.CLIENT_ID, secret: env.CLIENT_SECRET,
      value: createPluggyReader({ clientId: env.CLIENT_ID, clientSecret: env.CLIENT_SECRET }) };
  }
  return reader.value;
}

const receive = createCloudReceiver({
  inbox: (env) => new D1WebhookInbox(env.DB),
  schedule: async (env, signal) => { await env.EVENTS.send(signal); },
});

export default {
  fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    return receive(request, env, ctx);
  },

  async queue(batch: MessageBatch<Signal>, env: Env): Promise<void> {
    const inbox = new D1WebhookInbox(env.DB);
    for (const message of batch.messages) {
      const signal = message.body;
      if (!signal || typeof signal.clientId !== 'string' || typeof signal.eventId !== 'string'
        || signal.clientId !== env.CLIENT_ID.toLowerCase()) {
        message.ack();
        continue;
      }
      try {
        const result = await processWebhookSignal(signal, inbox, provider(env));
        if (result.state === 'retry') message.retry({ delaySeconds: result.delaySeconds ?? 5 });
        else message.ack();
      } catch {
        // Storage/configuration failures remain in D1 for scheduled recovery.
        // Never write provider errors, keys, request headers or payloads to logs.
        message.retry({ delaySeconds: 60 });
      }
    }
  },

  async scheduled(_controller: ScheduledController, env: Env): Promise<void> {
    // D1 is the durable outbox: recover a failed Queue send or expired message.
    const due = await new D1WebhookInbox(env.DB).due(env.CLIENT_ID.toLowerCase(), 25);
    if (due.length) await env.EVENTS.sendBatch(due.map(body => ({ body })));
  },
} satisfies ExportedHandler<Env, Signal>;
