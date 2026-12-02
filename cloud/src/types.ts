export interface Signal { clientId: string; eventId: string; }
export interface Env {
  DB: D1Database;
  EVENTS: Queue<Signal>;
  CLIENT_ID: string;
  CLIENT_SECRET: string;
  PLUGGY_WEBHOOK_SECRET: string;
  PLUGGY_WEBHOOK_PREVIOUS_SECRET?: string;
  ASSETS?: Fetcher;
  AUTH_PROVIDER?: 'cloudflare-access' | 'firebase';
  AUTH_TEAM_DOMAIN?: string;
  AUTH_AUDIENCE?: string;
  AUTH_ALLOWED_EMAIL_SHA256?: string;
  FIREBASE_PROJECT_ID?: string;
  FIREBASE_API_KEY?: string;
  FIREBASE_GOOGLE_LOGIN?: string;
  /** Administrative recovery only; never enabled in the production config. */
  DEVICE_PAIRING_ENABLED?: string;
}
