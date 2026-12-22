import { bearer, DeviceAuthStore, randomToken, TOKEN_PATTERN, tokenHash, UUID_PATTERN, type DeviceIdentity } from './device-auth';
import { createPluggyReader, ProviderError, PLUGGY_OAUTH_REDIRECT_URI } from './provider';
import type { Env } from './types';
import { getEmailLoginConfig } from './login-identity';
import { timestamp } from './bank-normalizers';

export const PUBLIC_ORIGIN = 'https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev';
type Provider = ReturnType<typeof createPluggyReader>;
// This marker is set only by administrative linking of a pre-authorized personal Item.
export const LINKED_MEUPLUGGY = 'linked-meupluggy';
const MEUPLUGGY_CONNECTOR_ID = 200;
interface Session {
  id: string; owner_id: string; device_id: string; provider_user_id: string;
  connection_id: string | null; state: string; expires_at: number;
}
interface Connection {
  id: string; owner_id: string; provider_user_id: string; deleted_at: number | null;
}
class ApiError extends Error {
  constructor(readonly status: number, readonly code: string, message: string) { super(message); }
}
const fail = (status: number, code: string, message: string): never => { throw new ApiError(status, code, message); };
const json = (body: object, status = 200) => Response.json(body, { status, headers: {
  'Cache-Control': 'no-store', Pragma: 'no-cache', 'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'no-referrer', Vary: 'Authorization', ...(status === 429 ? { 'Retry-After': '60' } : {}),
} });

async function body(request: Request, allowed: string[]): Promise<Record<string, unknown>> {
  if (request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase() !== 'application/json') {
    return fail(415, 'JSON_REQUIRED', 'Envie os dados em JSON.');
  }
  if (Number(request.headers.get('Content-Length')) > 4096) return fail(413, 'BODY_TOO_LARGE', 'Pedido muito grande.');
  if (!request.body) return fail(400, 'INVALID_REQUEST', 'Pedido incompleto.');
  const reader = request.body.getReader();
  let timer: ReturnType<typeof setTimeout> | undefined;
  const timeout = new Promise<never>((_, reject) => {
    timer = setTimeout(() => { void reader.cancel().catch(() => {}); reject(new ApiError(408, 'TIMEOUT', 'O envio demorou demais.')); }, 2000);
  });
  try {
    const consume = async () => {
      let size = 0, text = '';
      const decoder = new TextDecoder('utf-8', { fatal: true, ignoreBOM: false });
      while (true) {
        const chunk = await reader.read(); if (chunk.done) break;
        size += chunk.value.byteLength;
        if (size > 4096) { void reader.cancel().catch(() => {}); return fail(413, 'BODY_TOO_LARGE', 'Pedido muito grande.'); }
        text += decoder.decode(chunk.value, { stream: true });
      }
      const result = JSON.parse(text + decoder.decode());
      if (!result || typeof result !== 'object' || Array.isArray(result)
        || Object.keys(result).some(key => !allowed.includes(key))) return fail(400, 'INVALID_REQUEST', 'Pedido inválido.');
      return result as Record<string, unknown>;
    };
    return await Promise.race([consume(), timeout]);
  } catch (error) {
    if (error instanceof ApiError) throw error;
    return fail(400, 'INVALID_REQUEST', 'Pedido inválido.');
  } finally { clearTimeout(timer); }
}

function isUnassignedMeuPluggy(raw: unknown): boolean {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return false;
  const item = raw as { clientUserId?: unknown; connector?: { id?: unknown } };
  return item.clientUserId == null && item.connector?.id === MEUPLUGGY_CONNECTOR_ID;
}

function itemInfo(value: unknown, allowLinkedMeuPluggy = false) {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return fail(502, 'INVALID_PROVIDER', 'Resposta bancária incompleta.');
  const item = value as Record<string, unknown>;
  const userId = typeof item.clientUserId === 'string' && item.clientUserId !== LINKED_MEUPLUGGY
    ? item.clientUserId : allowLinkedMeuPluggy && isUnassignedMeuPluggy(item) ? LINKED_MEUPLUGGY : null;
  if (typeof item.id !== 'string' || !UUID_PATTERN.test(item.id) || userId === null
    || typeof item.status !== 'string' || !/^[A-Z][A-Z_0-9]{0,79}$/.test(item.status)) {
    return fail(502, 'INVALID_PROVIDER', 'Resposta bancária incompleta.');
  }
  const code = (value: unknown): string | null => typeof value === 'string' && /^[A-Z][A-Z_0-9]{0,99}$/.test(value) ? value : null;
  const connector = item.connector && typeof item.connector === 'object' ? item.connector as Record<string, unknown> : {};
  const name = (typeof connector.name === 'string' ? connector.name.replace(/[\u0000-\u001f\u007f]/g, '').slice(0, 100).trim() : '') || 'Instituição conectada';
  let updatedAt: string | null = null;
  try { updatedAt = timestamp(item.updatedAt); } catch { /* Incomplete Items cannot form snapshots. */ }
  const error = item.error && typeof item.error === 'object' ? item.error as Record<string, unknown> : {};
  return { id: item.id.toLowerCase(), userId, status: item.status,
    execution: code(item.executionStatus), error: code(error.code), name, updatedAt };
}

/** Owned, read-only banking API. No client can select a provider path or owner. */
export function createOpenFinanceApi(env: Env, provider: Provider, now: () => number = Date.now) {
  const clientId = env.CLIENT_ID.toLowerCase();
  const auth = new DeviceAuthStore(env.DB, clientId, now);
  const query = (sql: string, ...values: (string | number | null)[]) => env.DB.prepare(sql).bind(...values);

  async function device(request: Request): Promise<DeviceIdentity> {
    const identity = await auth.authenticate(request);
    if (!identity) return fail(401, 'AUTH_REQUIRED', 'Autorize este aparelho para continuar.');
    if (!await auth.limit('device:' + identity.id, 180)) return fail(429, 'RATE_LIMIT', 'Aguarde um minuto e tente novamente.');
    return identity;
  }

  async function connection(id: string, owner: string): Promise<Connection> {
    const row = UUID_PATTERN.test(id) ? await query(`SELECT id,owner_id,provider_user_id,deleted_at FROM app_connections
      WHERE client_id=? AND id=? AND owner_id=? AND deleted_at IS NULL`, clientId, id.toLowerCase(), owner).first<Connection>() : null;
    return row ?? fail(404, 'CONNECTION_NOT_FOUND', 'Conexão não encontrada.');
  }

  // The tombstone blocks reads and webhooks while the remote delete is unresolved.
  async function finishDisconnection(id: string, owner: string, providerUserId: string) {
    try {
      if (providerUserId !== LINKED_MEUPLUGGY) await provider.deleteItem(id);
    } catch (error) {
      if (!(error instanceof ProviderError && error.code === 'provider_not_found')) throw error;
    }
    await env.DB.batch([
      query('DELETE FROM app_authorized_accounts WHERE client_id=? AND connection_id=?', clientId, id),
      query('DELETE FROM app_page_cursors WHERE client_id=? AND connection_id=?', clientId, id),
      query("UPDATE app_connect_sessions SET state='cancelled' WHERE client_id=? AND connection_id=? AND state IN ('pending','starting','active')", clientId, id),
      query("UPDATE app_connections SET status='KATTO_DISCONNECTED' WHERE client_id=? AND id=? AND owner_id=? AND deleted_at IS NOT NULL", clientId, id, owner),
    ]);
  }

  async function recoverDisconnections() {
    const pending = await query(`SELECT id,owner_id,provider_user_id FROM app_connections
      WHERE client_id=? AND deleted_at IS NOT NULL AND status='KATTO_DISCONNECT_PENDING'
      ORDER BY observed_at ASC LIMIT 5`, clientId).all<{ id: string; owner_id: string; provider_user_id: string }>();
    for (const row of pending.results) {
      // Rotate failures so a persistently unavailable item cannot block the rest.
      const attempt = await query(`UPDATE app_connections SET observed_at=?
        WHERE client_id=? AND id=? AND owner_id=? AND status='KATTO_DISCONNECT_PENDING'`, now(), clientId, row.id, row.owner_id).run();
      if (attempt.meta.changes !== 1) continue;
      try { await finishDisconnection(row.id, row.owner_id, row.provider_user_id); }
      catch { /* Keep the tombstone for the next scheduled or manual attempt. */ }
    }
  }

  async function sessionByBrowser(request: Request): Promise<Session> {
    const raw = bearer(request);
    const row = raw ? await query(`SELECT s.* FROM app_connect_sessions s JOIN app_devices d
      ON d.client_id=s.client_id AND d.id=s.device_id
      WHERE s.client_id=? AND s.browser_hash=? AND s.expires_at>?
      AND d.revoked_at IS NULL AND d.expires_at>?`, clientId, await tokenHash(raw), now(), now()).first<Session>() : null;
    return row ?? fail(401, 'CONNECT_SESSION_EXPIRED', 'Abra uma nova conexão pelo Katto.');
  }

  async function attach(raw: unknown, session: Session, complete: boolean): Promise<string> {
    const item = itemInfo(raw);
    if (item.userId !== session.provider_user_id || session.connection_id && item.id !== session.connection_id) {
      return fail(403, 'ITEM_NOT_OWNED', 'A conexão não pertence a esta autorização.');
    }
    // All three statements share one D1 transaction. The final provider read may
    // have taken seconds: authorization is checked again at the actual write.
    const result = await env.DB.batch([
      query(`UPDATE app_connect_sessions SET connection_id=? WHERE client_id=? AND id=?
        AND state='active' AND (connection_id IS NULL OR connection_id=?) AND expires_at>?
        AND EXISTS(SELECT 1 FROM app_devices d WHERE d.client_id=app_connect_sessions.client_id
          AND d.id=app_connect_sessions.device_id AND d.revoked_at IS NULL AND d.expires_at>?)`,
        item.id, clientId, session.id, item.id, now(), now()),
      query(`INSERT INTO app_connections
        (client_id,id,owner_id,provider_user_id,source_session,institution_name,status,execution_status,error_code,provider_updated_at,observed_at)
        SELECT s.client_id,?,s.owner_id,s.provider_user_id,s.id,?,?,?,?,?,?
        FROM app_connect_sessions s JOIN app_devices d ON d.client_id=s.client_id AND d.id=s.device_id
        WHERE s.client_id=? AND s.id=? AND s.state='active' AND s.connection_id=? AND s.expires_at>?
        AND d.revoked_at IS NULL AND d.expires_at>?
        ON CONFLICT(client_id,id) DO UPDATE SET
        institution_name=excluded.institution_name,status=excluded.status,execution_status=excluded.execution_status,
        error_code=excluded.error_code,provider_updated_at=excluded.provider_updated_at,observed_at=excluded.observed_at
        WHERE app_connections.owner_id=excluded.owner_id AND app_connections.provider_user_id=excluded.provider_user_id
        AND app_connections.deleted_at IS NULL AND (app_connections.provider_updated_at IS NULL OR
        (excluded.provider_updated_at IS NOT NULL AND excluded.provider_updated_at>=app_connections.provider_updated_at))`,
        item.id, item.name, item.status, item.execution, item.error, item.updatedAt, now(),
        clientId, session.id, item.id, now(), now()),
      query(`UPDATE app_connect_sessions SET state=CASE WHEN ?=1 THEN 'completed' ELSE state END
        WHERE client_id=? AND id=? AND state='active' AND connection_id=? AND expires_at>?
        AND EXISTS(SELECT 1 FROM app_devices d WHERE d.client_id=app_connect_sessions.client_id
          AND d.id=app_connect_sessions.device_id AND d.revoked_at IS NULL AND d.expires_at>?)
        AND EXISTS(SELECT 1 FROM app_connections c WHERE c.client_id=app_connect_sessions.client_id
          AND c.id=app_connect_sessions.connection_id AND c.owner_id=app_connect_sessions.owner_id
          AND c.provider_user_id=app_connect_sessions.provider_user_id AND c.deleted_at IS NULL
          AND c.provider_updated_at IS ? AND c.status=? AND c.execution_status IS ? AND c.error_code IS ?)`,
        complete ? 1 : 0, clientId, session.id, item.id, now(), now(), item.updatedAt, item.status, item.execution, item.error),
    ]);
    if (result[2].meta.changes !== 1) {
      const current = await query(`SELECT s.* FROM app_connect_sessions s JOIN app_devices d
        ON d.client_id=s.client_id AND d.id=s.device_id WHERE s.client_id=? AND s.id=? AND s.expires_at>?
        AND d.revoked_at IS NULL AND d.expires_at>?`, clientId, session.id, now(), now()).first<Session>();
      if (current?.state !== 'completed' || current.connection_id !== item.id) {
        return fail(409, 'CONNECT_SESSION_CLOSED', 'Esta autorização foi encerrada. Abra uma nova conexão pelo Katto.');
      }
    }
    return item.id;
  }

  async function observeItem(raw: unknown): Promise<void> {
    if (!raw || typeof raw !== 'object') return;
    const reference = (raw as Record<string, unknown>).clientUserId;
    const linked = isUnassignedMeuPluggy(raw);
    if (!linked && !(typeof reference === 'string' && reference.startsWith('katto:'))) return;
    const item = itemInfo(raw, linked);
    const existing = await query(`SELECT owner_id,provider_user_id,deleted_at FROM app_connections
      WHERE client_id=? AND id=?`, clientId, item.id).first<Connection>();
    if (existing) {
      if (existing.deleted_at !== null || existing.provider_user_id !== item.userId) return;
      // An established ownership record outlives the original launch/device.
      await query(`UPDATE app_connections SET institution_name=?,status=?,execution_status=?,error_code=?,
        provider_updated_at=?,observed_at=? WHERE client_id=? AND id=? AND owner_id=? AND deleted_at IS NULL
        AND (provider_updated_at IS NULL OR (? IS NOT NULL AND ?>=provider_updated_at))`,
        item.name, item.status, item.execution, item.error, item.updatedAt, now(), clientId, item.id, existing.owner_id,
        item.updatedAt, item.updatedAt).run();
      if (item.status === 'UPDATED' && item.error === null) {
        await query(`UPDATE app_connect_sessions SET state='completed'
          WHERE client_id=? AND provider_user_id=? AND connection_id=? AND state='active' AND expires_at>?
          AND EXISTS(SELECT 1 FROM app_devices d WHERE d.client_id=app_connect_sessions.client_id
            AND d.id=app_connect_sessions.device_id AND d.revoked_at IS NULL AND d.expires_at>?)
          AND EXISTS(SELECT 1 FROM app_connections c WHERE c.client_id=app_connect_sessions.client_id
            AND c.id=app_connect_sessions.connection_id AND c.deleted_at IS NULL
            AND c.provider_updated_at IS ? AND c.status='UPDATED' AND c.error_code IS NULL)`,
          clientId, item.userId, item.id, now(), now(), item.updatedAt).run();
      }
      return;
    }
    const session = await query(`SELECT s.* FROM app_connect_sessions s JOIN app_devices d
      ON d.client_id=s.client_id AND d.id=s.device_id WHERE s.client_id=? AND s.provider_user_id=?
      AND s.state='active' AND s.expires_at>? AND s.browser_hash IS NOT NULL
      AND d.revoked_at IS NULL AND d.expires_at>? ORDER BY s.created_at DESC LIMIT 1`,
      clientId, item.userId, now(), now()).first<Session>();
    if (!session || session.connection_id && session.connection_id !== item.id) return;
    try { await attach(raw, session, item.status === 'UPDATED' && item.error === null); }
    catch (error) { if (!(error instanceof ApiError && error.code === 'CONNECT_SESSION_CLOSED')) throw error; }
  }

  function requireCompleteItem(raw: unknown, row: Connection) {
    const item = itemInfo(raw, row.provider_user_id === LINKED_MEUPLUGGY);
    if (item.id !== row.id || item.userId !== row.provider_user_id) return fail(403, 'ITEM_NOT_OWNED', 'Autorização da conexão não corresponde.');
    const detail = (raw as Record<string, unknown>).statusDetail;
    const staleProduct = detail && typeof detail === 'object' && Object.values(detail).some(value =>
      value && typeof value === 'object' && (value as Record<string, unknown>).isUpdated === false);
    if (!item.updatedAt || item.status !== 'UPDATED' || item.execution !== 'SUCCESS' || item.error || staleProduct) {
      return fail(409, 'SYNC_NOT_READY', 'A instituição ainda está preparando os dados. Tente sincronizar novamente em instantes.');
    }
    return item;
  }

  async function stillAuthorized(request: Request, row: Connection) {
    const current = await auth.authenticate(request);
    if (!current || current.ownerId !== row.owner_id) return fail(401, 'AUTH_REQUIRED', 'Autorize este aparelho para continuar.');
    await connection(row.id, row.owner_id);
  }

  async function refreshAccounts(row: Connection, request: Request) {
    const item = requireCompleteItem(await provider.fetchItem(row.id), row);
    const accounts = await provider.fetchAccounts(row.id);
    if (accounts.some(account => account.itemId !== row.id) || new Set(accounts.map(a => a.id)).size !== accounts.length) {
      return fail(502, 'INVALID_PROVIDER', 'Lista de contas inconsistente.');
    }
    const confirmed = requireCompleteItem(await provider.fetchItem(row.id), row);
    if (confirmed.updatedAt !== item.updatedAt) return fail(409, 'SYNC_CHANGED', 'Os dados mudaram durante a sincronização. Tente novamente.');
    await stillAuthorized(request, row);
    await env.DB.batch([
      query('DELETE FROM app_authorized_accounts WHERE client_id=? AND connection_id=?', clientId, row.id),
      ...accounts.map(a => query(`INSERT INTO app_authorized_accounts
        (client_id,connection_id,account_id,owner_id,currency,verified_at,provider_updated_at)
        SELECT ?,?,?,?,?,?,? WHERE EXISTS (SELECT 1 FROM app_connections
          WHERE client_id=? AND id=? AND owner_id=? AND deleted_at IS NULL)`,
        clientId, row.id, a.id, row.owner_id, a.currency, now(), item.updatedAt, clientId, row.id, row.owner_id)),
    ]);
    await stillAuthorized(request, row);
    return { accounts, snapshotVersion: item.updatedAt };
  }

  async function handle(request: Request): Promise<Response | null> {
    const url = new URL(request.url), path = url.pathname;
    if (!path.startsWith('/api/open-finance/') && !['/api/devices/pair', '/api/devices/current'].includes(path)) return null;
    try {
      if (!UUID_PATTERN.test(clientId) || !env.CLIENT_SECRET || !env.DB) return fail(503, 'NOT_CONFIGURED', 'Serviço temporariamente indisponível.');
      const origin = request.headers.get('Origin');
      if (origin && origin !== PUBLIC_ORIGIN) return fail(403, 'INVALID_ORIGIN', 'Origem não autorizada.');
      const transactionsPath = /^\/api\/open-finance\/connections\/([^/]+)\/accounts\/([^/]+)\/transactions$/.exec(path);
      if (url.search && !transactionsPath) return fail(400, 'INVALID_REQUEST', 'Parâmetros não aceitos.');
      if (path === '/api/open-finance/capabilities' && request.method === 'GET') {
        return json({ apiVersion: 1, provider: 'Pluggy', authentication: 'email',
          ready: getEmailLoginConfig(env) !== null, sandboxEnabled: false });
      }
      if (path === '/api/devices/pair' && request.method === 'POST') {
        if (env.DEVICE_PAIRING_ENABLED !== 'true') return json({ code: 'NOT_FOUND', error: 'Operação não encontrada.' }, 404);
        const ip = request.headers.get('CF-Connecting-IP') ?? 'local';
        if (!await auth.limit('pair:' + await tokenHash(ip), 12, 10 * 60_000)) return fail(429, 'RATE_LIMIT', 'Aguarde antes de tentar outro código.');
        const data = await body(request, ['code', 'deviceName']);
        if (typeof data.code !== 'string' || typeof data.deviceName !== 'string') return fail(400, 'INVALID_REQUEST', 'Informe o código e o nome do aparelho.');
        const result = await auth.pair(data.code.trim(), data.deviceName);
        return result ? json(result) : json({ code: 'INVALID_PAIR_CODE', error: 'Código inválido, expirado ou já utilizado.' }, 401);
      }
      if (path === '/api/open-finance/connect-sessions/bootstrap' && request.method === 'POST') {
        const data = await body(request, ['ticket']);
        if (typeof data.ticket !== 'string' || !TOKEN_PATTERN.test(data.ticket)) return fail(401, 'CONNECT_SESSION_EXPIRED', 'Abra a conexão pelo Katto.');
        const accessToken = randomToken();
        const row = await query(`UPDATE app_connect_sessions SET state='starting',browser_hash=?
          WHERE client_id=? AND ticket_hash=? AND state='pending' AND expires_at>?
          AND EXISTS(SELECT 1 FROM app_devices d WHERE d.client_id=app_connect_sessions.client_id
            AND d.id=app_connect_sessions.device_id AND d.revoked_at IS NULL AND d.expires_at>?) RETURNING *`,
          await tokenHash(accessToken), clientId, await tokenHash(data.ticket), now(), now()).first<Session>();
        if (!row) return fail(401, 'CONNECT_SESSION_EXPIRED', 'Abra uma nova conexão pelo Katto.');
        try {
          const result = await provider.createConnectToken(row.provider_user_id, row.connection_id ?? undefined, PLUGGY_OAUTH_REDIRECT_URI);
          const activated = await query(`UPDATE app_connect_sessions SET state='active'
            WHERE client_id=? AND id=? AND state='starting' AND expires_at>?
            AND EXISTS(SELECT 1 FROM app_devices d WHERE d.client_id=app_connect_sessions.client_id
              AND d.id=app_connect_sessions.device_id AND d.revoked_at IS NULL AND d.expires_at>?)`,
            clientId, row.id, now(), now()).run();
          if (activated.meta.changes !== 1) return fail(401, 'CONNECT_SESSION_EXPIRED', 'Abra uma nova conexão pelo Katto.');
          return json({ accessToken, connectToken: result.accessToken });
        } catch (error) {
          await query("UPDATE app_connect_sessions SET state='error' WHERE client_id=? AND id=? AND state='starting'", clientId, row.id).run();
          throw error;
        }
      }
      if (['/api/open-finance/connect-sessions/complete', '/api/open-finance/connect-sessions/cancel'].includes(path) && request.method === 'POST') {
        const session = await sessionByBrowser(request);
        if (!await auth.limit('browser:' + session.id, 20)) return fail(429, 'RATE_LIMIT', 'Aguarde antes de tentar novamente.');
        if (path.endsWith('/cancel')) {
          await body(request, []);
          const cancelled = await query("UPDATE app_connect_sessions SET state='cancelled' WHERE client_id=? AND id=? AND state='active'", clientId, session.id).run();
          if (cancelled.meta.changes !== 1) {
            const current = await sessionByBrowser(request);
            if (current.state === 'completed') return json({ received: true, connected: true });
            if (current.state !== 'cancelled') return fail(409, 'CONNECT_SESSION_CLOSED', 'Volte ao Katto para verificar a tentativa.');
          }
          return json({ received: true });
        }
        const data = await body(request, ['itemId']);
        if (typeof data.itemId !== 'string' || !UUID_PATTERN.test(data.itemId)) return fail(400, 'INVALID_REQUEST', 'Identificador de conexão inválido.');
        if (!['active', 'completed'].includes(session.state)) return fail(409, 'CONNECT_SESSION_CLOSED', 'Abra uma nova conexão pelo Katto.');
        if (session.state === 'completed') {
          if (session.connection_id !== data.itemId.toLowerCase()) return fail(409, 'CONNECTION_CONFLICT', 'A autorização já foi concluída.');
          return json({ connected: true, connectionId: session.connection_id });
        }
        const id = await attach(await provider.fetchItem(data.itemId.toLowerCase()), session, true);
        return json({ connected: true, connectionId: id });
      }

      const identity = await device(request);
      if (path === '/api/devices/current' && request.method === 'DELETE') {
        await auth.revoke(identity); return json({ revoked: true });
      }
      if (path === '/api/open-finance/connect-sessions' && request.method === 'POST') {
        if (!await auth.limit('connect:' + identity.ownerId, 6, 15 * 60_000)) return fail(429, 'RATE_LIMIT', 'Aguarde antes de abrir outra conexão.');
        const data = await body(request, ['connectionId']);
        if (data.connectionId !== undefined && typeof data.connectionId !== 'string') return fail(400, 'INVALID_REQUEST', 'Conexão inválida.');
        const owned = typeof data.connectionId === 'string' ? await connection(data.connectionId, identity.ownerId) : null;
        if (owned?.provider_user_id === LINKED_MEUPLUGGY) {
          return fail(409, 'USE_MEUPLUGGY', 'Gerencie a autorização original no Meu Pluggy.');
        }
        const id = crypto.randomUUID(), ticket = randomToken(), expiresAt = now() + 15 * 60_000;
        const providerUserId = owned?.provider_user_id ?? `katto:${identity.ownerId}:${id}`;
        await query(`INSERT INTO app_connect_sessions
          (client_id,id,owner_id,device_id,ticket_hash,provider_user_id,connection_id,created_at,expires_at)
          VALUES (?,?,?,?,?,?,?,?,?)`, clientId, id, identity.ownerId, identity.id, await tokenHash(ticket), providerUserId, owned?.id ?? null, now(), expiresAt).run();
        return json({ id, url: `${PUBLIC_ORIGIN}/open-finance/connect#ticket=${ticket}`, expiresAt: new Date(expiresAt).toISOString() }, 201);
      }
      const sessionPath = /^\/api\/open-finance\/connect-sessions\/([^/]+)$/.exec(path);
      if (sessionPath && request.method === 'GET') {
        const row = UUID_PATTERN.test(sessionPath[1]) ? await query(`SELECT * FROM app_connect_sessions
          WHERE client_id=? AND id=? AND owner_id=? AND device_id=?`, clientId, sessionPath[1].toLowerCase(), identity.ownerId, identity.id).first<Session>() : null;
        if (!row) return fail(404, 'SESSION_NOT_FOUND', 'Autorização não encontrada.');
        return json({ id: row.id, state: row.expires_at <= now() && row.state !== 'completed' ? 'expired' : ['starting', 'active'].includes(row.state) ? 'pending' : row.state === 'error' ? 'cancelled' : row.state,
          ...(row.connection_id && row.state === 'completed' ? { connectionId: row.connection_id } : {}) });
      }
      if (path === '/api/open-finance/connections' && request.method === 'GET') {
        const rows = await query(`SELECT id,institution_name,status,execution_status,error_code,provider_updated_at,deleted_at
          FROM app_connections WHERE client_id=? AND owner_id=?
          AND (deleted_at IS NULL OR status<>'KATTO_DISCONNECTED') ORDER BY observed_at DESC LIMIT 101`, clientId, identity.ownerId).all<{
            id: string; institution_name: string; status: string; execution_status: string | null; error_code: string | null; provider_updated_at: string | null;
            deleted_at: number | null;
          }>();
        if (rows.results.length > 100) return fail(409, 'CONNECTION_LIMIT', 'A lista excede o limite de sincronização. Remova conexões antigas no provedor.');
        return json({ connections: rows.results.map(row => ({ id: row.id, institutionName: row.institution_name,
          status: row.deleted_at === null ? row.status : 'DISCONNECT_PENDING',
          executionStatus: row.execution_status, errorCode: row.error_code, lastUpdatedAt: row.provider_updated_at })) });
      }
      const ownedPath = /^\/api\/open-finance\/connections\/([^/]+)$/.exec(path);
      if (ownedPath && request.method === 'DELETE') {
        const id = ownedPath[1].toLowerCase();
        const owner = identity.ownerId;
        const row = UUID_PATTERN.test(id) ? await query('SELECT status,deleted_at,provider_user_id FROM app_connections WHERE client_id=? AND id=? AND owner_id=?',
          clientId, id, owner).first<{ status: string; deleted_at: number | null; provider_user_id: string }>() : null;
        if (!row) return fail(404, 'CONNECTION_NOT_FOUND', 'Conexão não encontrada.');
        if (row.deleted_at !== null && row.status === 'KATTO_DISCONNECTED') return json({ disconnected: true });
        const marked = await query(`UPDATE app_connections SET deleted_at=COALESCE(deleted_at,?),status='KATTO_DISCONNECT_PENDING',observed_at=?
          WHERE client_id=? AND id=? AND owner_id=? AND (deleted_at IS NULL OR status<>'KATTO_DISCONNECTED')`,
          now(), now(), clientId, id, owner).run();
        if (marked.meta.changes === 1) await finishDisconnection(id, owner, row.provider_user_id);
        return json({ disconnected: true });
      }
      const accountsPath = /^\/api\/open-finance\/connections\/([^/]+)\/accounts$/.exec(path);
      if (accountsPath && request.method === 'GET') {
        const row = await connection(accountsPath[1], identity.ownerId);
        const snapshot = await refreshAccounts(row, request);
        return json({ snapshotVersion: snapshot.snapshotVersion, accounts: snapshot.accounts.map(({ itemId: _itemId, ...a }) => ({ ...a, connectionId: row.id })) });
      }
      if (transactionsPath && request.method === 'GET') {
        if ([...url.searchParams.keys()].some(k => k !== 'cursor') || url.searchParams.getAll('cursor').length > 1) return fail(400, 'INVALID_CURSOR', 'Cursor inválido.');
        const row = await connection(transactionsPath[1], identity.ownerId), accountId = transactionsPath[2].toLowerCase();
        if (!UUID_PATTERN.test(accountId)) return fail(404, 'ACCOUNT_NOT_FOUND', 'Conta não encontrada.');
        const snapshotVersion = request.headers.get('X-Katto-Snapshot');
        if (!snapshotVersion || snapshotVersion.length > 40 || !Number.isFinite(Date.parse(snapshotVersion))) return fail(400, 'SNAPSHOT_REQUIRED', 'Inicie a sincronização pelas contas.');
        let account = await query(`SELECT currency,verified_at,provider_updated_at FROM app_authorized_accounts
          WHERE client_id=? AND connection_id=? AND account_id=? AND owner_id=?`, clientId, row.id, accountId, identity.ownerId).first<{ currency: string; verified_at: number; provider_updated_at: string | null }>();
        if (!account || account.verified_at < now() - 5 * 60_000) {
          await refreshAccounts(row, request);
          account = await query(`SELECT currency,verified_at,provider_updated_at FROM app_authorized_accounts
            WHERE client_id=? AND connection_id=? AND account_id=? AND owner_id=?`, clientId, row.id, accountId, identity.ownerId)
            .first<{ currency: string; verified_at: number; provider_updated_at: string | null }>();
        }
        if (!account) return fail(404, 'ACCOUNT_NOT_FOUND', 'Conta não encontrada nesta conexão.');
        if (account.provider_updated_at !== snapshotVersion) return fail(409, 'SYNC_CHANGED', 'Os dados mudaram durante a sincronização. Tente novamente.');
        let after: string | undefined;
        const cursor = url.searchParams.get('cursor');
        if (cursor !== null) {
          const stored = TOKEN_PATTERN.test(cursor) ? await query(`SELECT upstream_after,provider_updated_at FROM app_page_cursors
            WHERE client_id=? AND token_hash=? AND owner_id=? AND connection_id=? AND account_id=? AND expires_at>?`,
            clientId, await tokenHash(cursor), identity.ownerId, row.id, accountId, now()).first<{ upstream_after: string; provider_updated_at: string | null }>() : null;
          if (!stored || stored.provider_updated_at !== account.provider_updated_at) return fail(400, 'INVALID_CURSOR', 'Paginação expirada ou incompatível. Sincronize novamente.');
          after = stored.upstream_after;
        }
        const page = await provider.fetchTransactionsPage(accountId, after, account.currency);
        if (page.results.some(t => t.accountId !== accountId)) return fail(502, 'INVALID_PROVIDER', 'Transações inconsistentes.');
        if (!page.nextAfter) {
          const confirmed = requireCompleteItem(await provider.fetchItem(row.id), row);
          if (confirmed.updatedAt !== account.provider_updated_at) return fail(409, 'SYNC_CHANGED', 'Os dados mudaram durante a sincronização. Tente novamente.');
        }
        await stillAuthorized(request, row);
        let nextCursor: string | null = null;
        if (page.nextAfter) {
          nextCursor = randomToken();
          await query(`INSERT INTO app_page_cursors(client_id,token_hash,owner_id,connection_id,account_id,upstream_after,provider_updated_at,expires_at)
            SELECT ?,?,?,?,?,?,?,? WHERE EXISTS (SELECT 1 FROM app_connections
              WHERE client_id=? AND id=? AND owner_id=? AND deleted_at IS NULL)`,
            clientId, await tokenHash(nextCursor), identity.ownerId, row.id, accountId, page.nextAfter,
            account.provider_updated_at, now() + 60 * 60_000, clientId, row.id, identity.ownerId).run();
        }
        await stillAuthorized(request, row);
        return json({ transactions: page.results, nextCursor });
      }
      return json({ code: 'NOT_FOUND', error: 'Operação não encontrada.' }, 404);
    } catch (error) {
      if (error instanceof ApiError) return json({ code: error.code, error: error.message }, error.status);
      if (error instanceof ProviderError) return json({ code: 'PROVIDER_UNAVAILABLE', error: 'A instituição está temporariamente indisponível. Tente novamente.' }, 502);
      return json({ code: 'SERVICE_UNAVAILABLE', error: 'Serviço temporariamente indisponível. Tente novamente.' }, 503);
    }
  }
  return { handle, observeItem, recoverDisconnections };
}

/** Bounded cleanup of temporary capabilities; banking ownership is retained. */
export async function cleanupOpenFinance(env: Env, now = Date.now()): Promise<void> {
  const day = 24 * 60 * 60_000;
  await env.DB.batch([
    env.DB.prepare('DELETE FROM app_page_cursors WHERE rowid IN (SELECT rowid FROM app_page_cursors WHERE expires_at<? LIMIT 500)').bind(now),
    env.DB.prepare('DELETE FROM app_pair_codes WHERE rowid IN (SELECT rowid FROM app_pair_codes WHERE expires_at<? LIMIT 500)').bind(now - day),
    env.DB.prepare('DELETE FROM app_connect_sessions WHERE rowid IN (SELECT rowid FROM app_connect_sessions WHERE expires_at<? LIMIT 500)').bind(now - 30 * day),
    env.DB.prepare('DELETE FROM app_rate_limits WHERE rowid IN (SELECT rowid FROM app_rate_limits WHERE updated_at<? LIMIT 500)').bind(now - day),
    env.DB.prepare(`DELETE FROM app_devices WHERE rowid IN (SELECT rowid FROM app_devices d
      WHERE (d.expires_at<? OR d.revoked_at<?) AND NOT EXISTS(SELECT 1 FROM app_connect_sessions s
        WHERE s.client_id=d.client_id AND s.device_id=d.id) LIMIT 500)`).bind(now - 30 * day, now - 30 * day),
  ]);
}
