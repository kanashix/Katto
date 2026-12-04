import { D1WebhookInbox } from './inbox';
import { createCloudReceiver } from './receiver';
import { createPluggyReader } from './provider';
import { processWebhookSignal } from './processor';
import type { Env, Signal } from './types';
import { cleanupOpenFinance, createOpenFinanceApi } from './openfinance';
import { connectPortal } from './portal';
import { cleanupEmailLogin, createEmailLoginApi } from './email-auth';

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

interface ScheduledTask {
  name: 'webhook_recovery' | 'disconnection_recovery' | 'open_finance_cleanup' | 'login_cleanup';
  run: () => Promise<void>;
}

/** Isolate maintenance failures while reporting only fixed, non-sensitive task names. */
async function runScheduledTasks(tasks: readonly ScheduledTask[]): Promise<void> {
  const failed: ScheduledTask['name'][] = [];
  for (const task of tasks) {
    try {
      await task.run();
    } catch {
      // Do not leak provider or storage details; the durable state remains available for recovery.
      failed.push(task.name);
    }
  }
  if (failed.length) throw new Error(`Scheduled maintenance failed: ${failed.join(', ')}.`);
}

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const path = new URL(request.url).pathname;
    if (path.startsWith('/api/auth/') || path.startsWith('/login/')) {
      const response = await createEmailLoginApi(env).handle(request);
      if (response) return response;
    }
    if (request.method === 'GET' && ['/open-finance/connect', '/open-finance/oauth-return'].includes(path)) {
      return connectPortal(path.endsWith('oauth-return'));
    }
    if (path === '/open-finance/font.woff2' && request.method === 'GET' && env.ASSETS) {
      return env.ASSETS.fetch(new Request(new URL('/Satoshi-Variable.woff2', request.url), { method: 'GET' }));
    }
    if (path.startsWith('/api/open-finance/') || path.startsWith('/api/devices/')) {
      try {
        const response = await createOpenFinanceApi(env, provider(env)).handle(request);
        if (response) return response;
      } catch {
        return Response.json({ code: 'SERVICE_UNAVAILABLE', error: 'Serviço temporariamente indisponível.' }, {
          status: 503, headers: { 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' },
        });
      }
    }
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
        const result = await processWebhookSignal(signal, inbox, provider(env), Date.now,
          createOpenFinanceApi(env, provider(env)).observeItem);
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
    await runScheduledTasks([
      { name: 'webhook_recovery', run: async () => {
        // D1 is the durable outbox: failed Queue sends remain due for the next scheduled run.
        const due = await new D1WebhookInbox(env.DB).due(env.CLIENT_ID.toLowerCase(), 25);
        if (due.length) await env.EVENTS.sendBatch(due.map(body => ({ body })));
      } },
      { name: 'disconnection_recovery', run: async () => { await createOpenFinanceApi(env, provider(env)).recoverDisconnections(); } },
      { name: 'open_finance_cleanup', run: async () => { await cleanupOpenFinance(env); } },
      { name: 'login_cleanup', run: async () => { await cleanupEmailLogin(env); } },
    ]);
  },
} satisfies ExportedHandler<Env, Signal>;
