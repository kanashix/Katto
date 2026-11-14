export interface Signal { clientId: string; eventId: string; }
export interface Env {
  DB: D1Database;
  EVENTS: Queue<Signal>;
  CLIENT_ID: string;
  CLIENT_SECRET: string;
  PLUGGY_WEBHOOK_SECRET: string;
  PLUGGY_WEBHOOK_PREVIOUS_SECRET?: string;
}
