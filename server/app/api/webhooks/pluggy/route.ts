import 'server-only';
import { readWebhookConfiguration } from '../../../../lib/webhook-config';
import { createPluggyWebhookHandler } from '../../../../lib/pluggy-webhook-handler';
import { SqliteWebhookInbox } from '../../../../lib/webhook-inbox';

export const runtime = 'nodejs';
export const dynamic = 'force-dynamic';

let inbox: { path: string; value: SqliteWebhookInbox } | undefined;

export const POST = createPluggyWebhookHandler({
  configuration: readWebhookConfiguration,
  inbox(configuration) {
    if (inbox?.path !== configuration.databasePath) {
      inbox?.value.close();
      inbox = { path: configuration.databasePath, value: new SqliteWebhookInbox(configuration.databasePath) };
    }
    return inbox.value;
  },
});
