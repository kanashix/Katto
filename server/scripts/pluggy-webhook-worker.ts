import { setTimeout as delay } from 'node:timers/promises';
import { getPluggyClient } from '../lib/pluggy';
import { readWebhookWorkerConfiguration } from '../lib/webhook-config';
import { SqliteWebhookInbox } from '../lib/webhook-inbox';
import { processOneWebhook } from '../lib/pluggy-webhook-worker';

async function main() {
  const configuration = readWebhookWorkerConfiguration();
  const args = process.argv.slice(2);
  if (args.length && !(args.length === 1 && ['--once', '--stats'].includes(args[0]))
    && !(args.length === 2 && args[0] === '--retry-dead')) {
    throw new Error('Invalid worker arguments.');
  }
  const inbox = new SqliteWebhookInbox(configuration.databasePath);
  try {
    if (args[0] === '--stats') {
      console.info(JSON.stringify(inbox.stats(configuration.clientId)));
      return;
    }
    if (args[0] === '--retry-dead') {
      const retried = inbox.retryDead(configuration.clientId, args[1]);
      console.info(JSON.stringify({ retried }));
      if (!retried) process.exitCode = 1;
      return;
    }
    // Validate credentials before claiming a job; API calls happen only when a
    // durable signal exists. Never print credentials or provider errors.
    const client = getPluggyClient();
    let stopping = false;
    const stop = () => { stopping = true; };
    process.once('SIGTERM', stop);
    process.once('SIGINT', stop);
    console.info('Pluggy webhook worker ready.');
    try {
      do {
        const result = await processOneWebhook({ inbox, client, clientId: configuration.clientId });
        if (result !== 'idle') console.info(JSON.stringify({ result }));
        if (args[0] === '--once') break;
        if (result === 'idle' && !stopping) await delay(1_000);
      } while (!stopping);
    } finally {
      process.removeListener('SIGTERM', stop);
      process.removeListener('SIGINT', stop);
    }
  } finally { inbox.close(); }
}

main().catch(() => {
  console.error('Pluggy webhook worker stopped. Check server configuration and persistent storage.');
  process.exitCode = 1;
});
