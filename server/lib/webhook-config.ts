import 'server-only';
import { isAbsolute } from 'node:path';

export interface WebhookWorkerConfiguration {
  clientId: string;
  databasePath: string;
}
export interface WebhookConfiguration extends WebhookWorkerConfiguration {
  secret: string;
  previousSecret?: string;
}

export class MissingWebhookConfiguration extends Error {
  constructor() { super('Webhook configuration is unavailable.'); }
}

export const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
type Environment = Record<string, string | undefined>;

export function readWebhookWorkerConfiguration(environment: Environment = process.env): WebhookWorkerConfiguration {
  const clientId = environment.CLIENT_ID?.trim();
  const databasePath = environment.PLUGGY_WEBHOOK_DB_PATH?.trim();
  if (!clientId || !UUID.test(clientId) || !databasePath || !isAbsolute(databasePath)) {
    throw new MissingWebhookConfiguration();
  }
  return { clientId: clientId.toLowerCase(), databasePath };
}

export function readWebhookConfiguration(environment: Environment = process.env): WebhookConfiguration {
  const worker = readWebhookWorkerConfiguration(environment);
  const secret = environment.PLUGGY_WEBHOOK_SECRET;
  const previousSecret = environment.PLUGGY_WEBHOOK_PREVIOUS_SECRET || undefined;
  if (!secret || secret.trim() !== secret || secret.length < 32 || secret.length > 256
    || (previousSecret && (previousSecret.trim() !== previousSecret || previousSecret.length < 32 || previousSecret.length > 256))) {
    throw new MissingWebhookConfiguration();
  }
  return { ...worker, secret, previousSecret };
}
