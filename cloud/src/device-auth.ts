export const TOKEN_PATTERN = /^[A-Za-z0-9_-]{43}$/;
export const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const DEVICE_LIFETIME_MS = 90 * 24 * 60 * 60 * 1000;

export function randomToken(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  return btoa(String.fromCharCode(...bytes)).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
}
export async function tokenHash(raw: string): Promise<string> {
  const bytes = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(raw));
  return [...new Uint8Array(bytes)].map(x => x.toString(16).padStart(2, '0')).join('');
}
export function bearer(request: Request): string | null {
  return /^Bearer ([A-Za-z0-9_-]{43})$/.exec(request.headers.get('Authorization') ?? '')?.[1] ?? null;
}
export interface DeviceIdentity { id: string; ownerId: string }

/** Opaque device credentials are stored only as hashes, scoped to the Pluggy app. */
export class DeviceAuthStore {
  constructor(readonly db: D1Database, readonly clientId: string, readonly now: () => number = Date.now) {}

  async limit(key: string, maximum: number, windowMs = 60_000): Promise<boolean> {
    const time = this.now(), window = Math.floor(time / windowMs) * windowMs;
    const result = await this.db.prepare(`INSERT INTO app_rate_limits
      (client_id,limit_key,window_start,used,updated_at) VALUES (?,?,?,1,?)
      ON CONFLICT(client_id,limit_key) DO UPDATE SET
      used=CASE WHEN window_start=excluded.window_start THEN used+1 ELSE 1 END,
      window_start=excluded.window_start,updated_at=excluded.updated_at RETURNING used`)
      .bind(this.clientId, key, window, time).first<{ used: number }>();
    return !!result && result.used <= maximum;
  }

  async pair(code: string, deviceName: string) {
    if (!TOKEN_PATTERN.test(code) || !deviceName.trim() || deviceName.length > 80) return null;
    const time = this.now(), id = crypto.randomUUID(), accessToken = randomToken();
    const codeHash = await tokenHash(code), secretHash = await tokenHash(accessToken);
    const expiresAt = time + DEVICE_LIFETIME_MS;
    // The claim and conditional insert share D1's atomic batch. A losing caller
    // can neither replace the claim nor obtain another device from the code.
    const result = await this.db.batch([
      this.db.prepare(`UPDATE app_pair_codes SET claimed_device_id=?
        WHERE client_id=? AND code_hash=? AND expires_at>? AND claimed_device_id IS NULL`)
        .bind(id, this.clientId, codeHash, time),
      this.db.prepare(`INSERT INTO app_devices
        (client_id,id,owner_id,token_hash,device_name,created_at,expires_at)
        SELECT client_id,?,owner_id,?,?,?,? FROM app_pair_codes
        WHERE client_id=? AND code_hash=? AND claimed_device_id=? AND expires_at>?`)
        .bind(id, secretHash, deviceName.trim(), time, expiresAt, this.clientId, codeHash, id, time),
    ]);
    return result[1]?.meta.changes === 1
      ? { accessToken, deviceId: id, expiresAt: new Date(expiresAt).toISOString() } : null;
  }

  async authenticate(request: Request): Promise<DeviceIdentity | null> {
    const raw = bearer(request);
    if (!raw) return null;
    const row = await this.db.prepare(`SELECT id,owner_id FROM app_devices
      WHERE client_id=? AND token_hash=? AND expires_at>? AND revoked_at IS NULL`)
      .bind(this.clientId, await tokenHash(raw), this.now()).first<{ id: string; owner_id: string }>();
    return row ? { id: row.id, ownerId: row.owner_id } : null;
  }

  async revoke(device: DeviceIdentity): Promise<void> {
    await this.db.batch([
      this.db.prepare('UPDATE app_devices SET revoked_at=? WHERE client_id=? AND id=? AND owner_id=?')
        .bind(this.now(), this.clientId, device.id, device.ownerId),
      this.db.prepare(`UPDATE app_connect_sessions SET state='cancelled'
        WHERE client_id=? AND device_id=? AND state IN ('pending','starting','active')`)
        .bind(this.clientId, device.id),
    ]);
  }
}
