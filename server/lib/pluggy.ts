import 'server-only';
import { PluggyClient } from 'pluggy-sdk';

export class MissingPluggyConfiguration extends Error {
  constructor() {
    super('Pluggy is not configured on the server.');
    this.name = 'MissingPluggyConfiguration';
  }
}

type Credentials = { clientId: string; clientSecret: string };

/** Lazy initialization lets builds and unauthenticated requests run without keys. */
export function createClientProvider<T>(
  readEnvironment: () => { CLIENT_ID?: string; CLIENT_SECRET?: string },
  construct: (credentials: Credentials) => T,
): () => T {
  let instance: T | undefined;
  return () => {
    if (instance !== undefined) return instance;
    const env = readEnvironment();
    const clientId = env.CLIENT_ID?.trim();
    const clientSecret = env.CLIENT_SECRET?.trim();
    if (!clientId || !clientSecret) throw new MissingPluggyConfiguration();
    instance = construct({ clientId, clientSecret });
    return instance;
  };
}

// Never import this module into a Client Component or expose these names via next.config.
// Reusing the client preserves the SDK's server-side API Key cache.
export const getPluggyClient = createClientProvider(
  () => ({ CLIENT_ID: process.env.CLIENT_ID, CLIENT_SECRET: process.env.CLIENT_SECRET }),
  (credentials) => new PluggyClient(credentials),
);
