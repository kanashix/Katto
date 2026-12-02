import { DEVICE_LIFETIME_MS, DeviceAuthStore, randomToken, TOKEN_PATTERN, tokenHash, UUID_PATTERN } from './device-auth';
import { allowedLoginEmailHash, createLoginIdentityVerifier, getEmailLoginConfig, type VerifyLoginIdentity } from './login-identity';
import { PUBLIC_ORIGIN } from './openfinance';
import type { Env } from './types';

const START = '/api/auth/login-sessions';
const EXCHANGE = START + '/exchange';
const PAGE = '/login/email';
const APPROVE = PAGE + '/approve';
const LOGIN_LIFETIME = 10 * 60_000;
const CODE_LIFETIME = 2 * 60_000;
const JSON_LIMIT = 4096;

class LoginError extends Error {
  constructor(readonly status: number, readonly code: string, message: string) { super(message); }
}
function fail(status: number, code: string, message: string): never {
  throw new LoginError(status, code, message);
}

const securityHeaders = {
  'Cache-Control': 'no-store', 'Referrer-Policy': 'no-referrer',
  'X-Content-Type-Options': 'nosniff', 'X-Frame-Options': 'DENY',
};
const json = (data: object, status = 200) => Response.json(data, {
  status, headers: { ...securityHeaders, ...(status === 429 ? { 'Retry-After': '60' } : {}) },
});
function invalid() { return fail(400, 'INVALID_REQUEST', 'Pedido de acesso inválido.'); }
function expired() { return fail(410, 'LOGIN_EXPIRED', 'A solicitação expirou ou já foi usada. Inicie a entrada novamente no Katto.'); }
function denied() { return fail(401, 'LOGIN_NOT_AUTHORIZED', 'Entre com o e-mail autorizado e verificado para continuar.'); }

async function readBody(request: Request, fields: string[]): Promise<Record<string, unknown>> {
  if (request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase() !== 'application/json') {
    return fail(415, 'JSON_REQUIRED', 'Envie os dados em JSON.');
  }
  if (Number(request.headers.get('Content-Length')) > JSON_LIMIT) return fail(413, 'BODY_TOO_LARGE', 'Pedido muito grande.');
  if (!request.body) return invalid();
  const reader = request.body.getReader();
  let timer: ReturnType<typeof setTimeout> | undefined;
  const timeout = new Promise<never>((_, reject) => {
    timer = setTimeout(() => {
      reject(new LoginError(408, 'TIMEOUT', 'O envio demorou demais.'));
      void reader.cancel().catch(() => {});
    }, 2000);
  });
  async function consume() {
    const decoder = new TextDecoder('utf-8', { fatal: true, ignoreBOM: false });
    let size = 0;
    let text = '';
    for (;;) {
      const chunk = await reader.read();
      if (chunk.done) break;
      size += chunk.value.byteLength;
      if (size > JSON_LIMIT) {
        void reader.cancel().catch(() => {});
        return fail(413, 'BODY_TOO_LARGE', 'Pedido muito grande.');
      }
      text += decoder.decode(chunk.value, { stream: true });
    }
    const result = JSON.parse(text + decoder.decode());
    if (!result || typeof result !== 'object' || Array.isArray(result)
      || Object.keys(result).some(key => !fields.includes(key))) return invalid();
    return result as Record<string, unknown>;
  }
  try {
    return await Promise.race([consume(), timeout]);
  } catch (error) {
    if (error instanceof LoginError) throw error;
    return invalid();
  } finally {
    clearTimeout(timer);
  }
}

async function s256(verifier: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
  return btoa(String.fromCharCode(...new Uint8Array(digest))).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
}
const uuid = (input: unknown): input is string => typeof input === 'string' && UUID_PATTERN.test(input);
const token = (input: unknown): input is string => typeof input === 'string' && TOKEN_PATTERN.test(input);

interface LoginPage { id: string; state: string; deviceName: string; firebaseKey?: string; googleProject?: string }
const escapeHtml = (value: string) => value.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
  .replaceAll('"', '&quot;').replaceAll("'", '&#39;');

const pageScript = String.raw`
// Keep the PKCE request URL until completion so reloading preserves the attempt.
const status = document.getElementById('status');
const form = document.getElementById('login');
const finish = document.getElementById('finish');
const reset = document.getElementById('reset');
const verify = document.getElementById('verify');
const email = document.getElementById('email');
const password = document.getElementById('password');
const googleButton = document.getElementById('google-login');
let googleLogin;
let unverifiedToken;
let busy = false;
async function post(url, data) {
  return fetch(url, {
    method: 'POST', headers: {'Content-Type': 'application/json', 'X-Firebase-Locale': 'pt-BR'},
    body: JSON.stringify(data), redirect: 'error', cache: 'no-store', signal: AbortSignal.timeout(12000)
  });
}
async function firebase(action, data) {
  const response = await post('https://identitytoolkit.googleapis.com/v1/accounts:' + action + '?key=' + firebaseKey, data);
  return response.ok ? response.json() : null;
}
function message(text) { status.textContent = text; }
function lock(value) {
  busy = value;
  for (const button of form.querySelectorAll('button')) {
    button.disabled = value || (button === googleButton && !googleLogin);
  }
}
async function approve(idToken) {
  const response = await post('/login/email/approve', {id, state, ...(idToken ? {idToken} : {})});
  const result = await response.json();
  if (!response.ok) {
    message(result.error || 'Não foi possível autorizar o acesso.');
    return;
  }
  const redirect = new URL(result.redirectUrl);
  if (redirect.protocol !== 'katto:' || redirect.host !== 'open-finance' || redirect.pathname !== '/login') {
    throw new Error('Invalid callback');
  }
  finish.href = redirect.href;
  finish.hidden = false;
  form.hidden = true;
  message('Aparelho autorizado. Volte ao Katto para concluir a entrada.');
  finish.focus();
}
googleButton?.addEventListener('click', async () => {
  if (busy || !googleLogin) return;
  lock(true);
  message('Escolha a conta Google autorizada…');
  try {
    await approve(await googleLogin());
  } catch (error) {
    switch (error?.code) {
      case 'auth/popup-closed-by-user':
      case 'auth/cancelled-popup-request':
        message('A entrada com Google foi cancelada. Você pode tentar novamente.');
        break;
      case 'auth/popup-blocked':
        message('Permita a janela de login no navegador ou entre com e-mail e senha abaixo.');
        break;
      default:
        message('Não foi possível entrar com Google. Tente novamente ou entre com e-mail e senha abaixo.');
    }
  } finally { lock(false); }
});
async function prepareGoogle() {
  try {
    const [{ initializeApp }, sdk] = await Promise.all([
      import('https://www.gstatic.com/firebasejs/13.4.0/firebase-app.js'),
      import('https://www.gstatic.com/firebasejs/13.4.0/firebase-auth.js')
    ]);
    const app = initializeApp({apiKey: firebaseKey, projectId: googleProject, authDomain: googleProject + '.firebaseapp.com'});
    const auth = sdk.initializeAuth(app, { persistence: sdk.inMemoryPersistence, popupRedirectResolver: sdk.browserPopupRedirectResolver });
    const provider = new sdk.GoogleAuthProvider();
    provider.setCustomParameters({ prompt: 'select_account' });
    googleLogin = async () => {
      const result = await sdk.signInWithPopup(auth, provider);
      try { return await result.user.getIdToken(); }
      finally { await sdk.signOut(auth).catch(() => {}); }
    };
    googleButton.disabled = busy;
  } catch {
    googleButton.hidden = true;
    document.getElementById('password-options').open = true;
    if (!busy && !form.hidden) message('A entrada com Google está temporariamente indisponível. Use seu e-mail e senha.');
  }
}
if (googleButton) void prepareGoogle();
form.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (busy) return;
  lock(true);
  message('Verificando o acesso…');
  try {
    if (!firebaseKey) { await approve(); return; }
    unverifiedToken = undefined;
    verify.hidden = true;
    const credentials = {email: email.value.trim(), password: password.value, returnSecureToken: true};
    password.value = '';
    const user = await firebase('signInWithPassword', credentials);
    if (!user || typeof user.idToken !== 'string') {
      message('Não foi possível entrar. Confira o e-mail e a senha.');
      return;
    }
    const claims = JSON.parse(atob(user.idToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    if (claims.email_verified !== true) {
      unverifiedToken = user.idToken;
      verify.hidden = false;
      message('Confirme seu e-mail antes de entrar. Depois da confirmação, entre novamente.');
      return;
    }
    await approve(user.idToken);
  } catch {
    message('A entrada não foi concluída. Confira a conexão e tente novamente.');
  } finally { lock(false); }
});
verify?.addEventListener('click', async () => {
  if (!unverifiedToken || busy) return;
  lock(true);
  try {
    const sent = await firebase('sendOobCode', {requestType: 'VERIFY_EMAIL', idToken: unverifiedToken});
    message(sent ? 'Confira sua caixa de entrada e confirme o e-mail. Depois, entre novamente.'
      : 'Não foi possível enviar a confirmação. Aguarde e tente novamente.');
    if (sent) {
      unverifiedToken = undefined;
      verify.hidden = true;
    }
  } catch { message('Confira a conexão e tente enviar a confirmação novamente.'); }
  finally { lock(false); }
});
reset?.addEventListener('click', async () => {
  if (busy || !email.reportValidity()) return;
  lock(true);
  try {
    await firebase('sendOobCode', {requestType: 'PASSWORD_RESET', email: email.value.trim()});
    message('Se houver uma conta para esse e-mail, você receberá o link para redefinir a senha.');
  } catch { message('Confira a conexão e tente solicitar a redefinição novamente.'); }
  finally { lock(false); }
});`;

function browserPage(status: string, httpStatus: number, page?: LoginPage): Response {
  const nonce = randomToken();
  const fields = page?.firebaseKey ? `
    <label for="email">E-mail</label>
    <input id="email" type="email" autocomplete="username" maxlength="254" required>
    <label for="password">Senha</label>
    <input id="password" type="password" autocomplete="current-password" maxlength="4096" required>
    <button type="submit">Entrar e autorizar</button>
    <button type="button" class="secondary" id="reset">Redefinir senha</button>
    <button type="button" class="secondary" id="verify" hidden>Enviar confirmação por e-mail</button>`
    : '<button type="submit">Autorizar este aparelho</button>';
  const loginFields = page?.googleProject
    ? `<button type="button" id="google-login" disabled>Entrar com Google</button>
      <details id="password-options"><summary>Entrar com e-mail e senha</summary>
      <div class="password-fields">${fields}</div></details>`
    : fields;
  const statusMarkup = `<p id="status" role="status">${escapeHtml(status)}</p>`;
  const controls = page ? `
    <p>Autorize <strong>${escapeHtml(page.deviceName)}</strong> somente se você abriu esta página pelo app.</p>
    <form id="login">${loginFields}</form>
    ${statusMarkup}<a id="finish" hidden>Voltar ao Katto</a>
    <script nonce="${nonce}">
    const {id, state, firebaseKey, googleProject} = ${JSON.stringify({ id: page.id, state: page.state, firebaseKey: page.firebaseKey, googleProject: page.googleProject })};
    ${pageScript}
    </script>` : statusMarkup;
  const html = `<!doctype html>
<html lang="pt-BR"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="#FFF3C3"><title>Entrar no Katto</title>
<style nonce="${nonce}">
@font-face{font-family:Satoshi;src:url('/open-finance/font.woff2') format('woff2');font-weight:300 900;font-display:swap}
:root{--space-1:4px;--space-2:8px;--space-3:16px;--space-4:24px;--space-5:32px;--space-6:48px;--space-7:64px;
color:#032F32;background:#FFF3C3;font-family:Satoshi,system-ui,sans-serif}
*{box-sizing:border-box}body{margin:0;padding:var(--space-4)}main{max-width:520px;margin:var(--space-6) auto}
.brand{font-size:28px;color:#04704E;font-weight:700}h1{font-size:clamp(28px,8vw,36px);line-height:1.15;margin:var(--space-5) 0 var(--space-3)}
p{line-height:1.5;margin:0 0 var(--space-4);overflow-wrap:anywhere}
#login:not([hidden]) + #status:not(:empty){margin-top:var(--space-4)}
#status:empty{position:absolute}
#status:not(:empty){padding:var(--space-3);background:#DEE9E3;border-radius:16px}
form,.password-fields{display:grid;gap:var(--space-2)}summary{padding:var(--space-2) 0;cursor:pointer}.password-fields{margin-top:var(--space-2)}label{font-weight:700}
input,button,a{font:inherit;min-height:48px;border-radius:16px;padding:var(--space-2) var(--space-3)}
input{color:#032F32;background:#DEE9E3;border:1px solid #04704E;margin-bottom:var(--space-2);min-width:0}
button,a{color:#FFF3C3;background:#04704E;border:1px solid #04704E;font-weight:700;cursor:pointer}
a{display:flex;justify-content:center;align-items:center;text-decoration:none}
.secondary,button:disabled{background:transparent;color:#032F32}
:focus-visible{outline:3px solid #032F32;outline-offset:var(--space-1)}[hidden]{display:none!important}
</style></head><body><main><div class="brand">Katto</div><h1>Entrar no Katto</h1>
${controls}
</main></body></html>`;
  const identity = page?.firebaseKey ? ' https://identitytoolkit.googleapis.com' : '';
  const sdk = page?.googleProject ? ' https://www.gstatic.com https://apis.google.com' : '';
  const frames = page?.googleProject ? ` frame-src https://${page.googleProject}.firebaseapp.com https://accounts.google.com;` : '';
  const googleApi = page?.googleProject ? ' https://securetoken.googleapis.com https://www.googleapis.com' : '';
  return new Response(html, { status: httpStatus, headers: {
    ...securityHeaders, 'Content-Type': 'text/html; charset=utf-8',
    'Content-Security-Policy': `default-src 'none'; script-src 'nonce-${nonce}'${sdk}; style-src 'nonce-${nonce}'; font-src 'self'; connect-src 'self'${identity}${googleApi};${frames} base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
    'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
  } });
}

export function createEmailLoginApi(env: Env, now: () => number = Date.now, verifyIdentity?: VerifyLoginIdentity) {
  const clientId = env.CLIENT_ID?.toLowerCase() ?? '';
  const auth = new DeviceAuthStore(env.DB, clientId, now);
  const config = getEmailLoginConfig(env);
  const verify = verifyIdentity ?? (config ? createLoginIdentityVerifier(config, now) : undefined);

  return { async handle(request: Request): Promise<Response | null> {
    const url = new URL(request.url);
    const path = url.pathname;
    if (path !== START && path !== EXCHANGE && path !== PAGE && path !== APPROVE) return null;
    const page = path === PAGE && request.method === 'GET';
    try {
      if (!config || !verify || !env.DB || !uuid(clientId)) {
        return fail(503, 'EMAIL_LOGIN_NOT_CONFIGURED', 'A entrada por e-mail ainda não está configurada no Katto.');
      }
      if (!page && (request.method !== 'POST' || path === PAGE)) return fail(405, 'METHOD_NOT_ALLOWED', 'Método não aceito.');
      const origin = request.headers.get('Origin');
      if (!page && (path === APPROVE ? origin !== PUBLIC_ORIGIN : origin !== null && origin !== PUBLIC_ORIGIN)) {
        return fail(403, 'INVALID_ORIGIN', 'Origem não autorizada.');
      }
      if (!page && url.search) return invalid();
      const requester = await tokenHash(request.headers.get('CF-Connecting-IP') ?? 'local');
      if (!await auth.limit('email-login:' + path + ':' + requester, path === START ? 12 : 30)) {
        return fail(429, 'RATE_LIMIT', 'Aguarde antes de tentar entrar novamente.');
      }
      if (path === START) {
        const { codeChallenge, state, deviceName } = await readBody(request, ['codeChallenge', 'state', 'deviceName']);
        if (!token(codeChallenge) || !/[AEIMQUYcgkosw048]$/.test(codeChallenge) || !token(state)
          || typeof deviceName !== 'string' || !deviceName.trim() || deviceName.length > 80
          || /[\u0000-\u001f\u007f]/.test(deviceName)) return invalid();
        const id = crypto.randomUUID();
        const time = now();
        const expiresAt = time + LOGIN_LIFETIME;
        await env.DB.prepare(`INSERT INTO app_email_login_sessions
          (client_id,id,code_challenge,state_hash,device_name,created_at,expires_at) VALUES (?,?,?,?,?,?,?)`)
          .bind(clientId, id, codeChallenge, await tokenHash(state), deviceName.trim(), time, expiresAt).run();
        return json({ id, url: PUBLIC_ORIGIN + PAGE + '?request=' + id + '&state=' + state,
          expiresAt: new Date(expiresAt).toISOString() }, 201);
      }
      if (path === EXCHANGE) {
        const { id, code, codeVerifier } = await readBody(request, ['id', 'code', 'codeVerifier']);
        if (!uuid(id) || !token(code) || typeof codeVerifier !== 'string'
          || !/^[A-Za-z0-9._~-]{43,128}$/.test(codeVerifier)) return invalid();
        const [codeHash, challenge] = await Promise.all([tokenHash(code), s256(codeVerifier)]);
        const time = now();
        const expiresAt = time + DEVICE_LIFETIME_MS;
        const deviceId = crypto.randomUUID();
        const accessToken = randomToken();
        const result = await env.DB.batch([
          env.DB.prepare(`UPDATE app_email_login_sessions SET claimed_device_id=?
            WHERE client_id=? AND id=? AND code_hash=? AND code_challenge=? AND email_hash=?
              AND code_expires_at>? AND expires_at>? AND claimed_device_id IS NULL
              AND EXISTS (SELECT 1 FROM app_email_owners o WHERE o.client_id=app_email_login_sessions.client_id
                AND o.email_hash=app_email_login_sessions.email_hash AND o.owner_id=app_email_login_sessions.owner_id)`)
            .bind(deviceId, clientId, id, codeHash, challenge, config.emailHash, time, time),
          env.DB.prepare(`INSERT INTO app_devices (client_id,id,owner_id,token_hash,device_name,created_at,expires_at)
            SELECT client_id,?,owner_id,?,device_name,?,? FROM app_email_login_sessions
            WHERE client_id=? AND id=? AND claimed_device_id=?`)
            .bind(deviceId, await tokenHash(accessToken), time, expiresAt, clientId, id, deviceId),
        ]);
        if (result[1]?.meta.changes !== 1) {
          return fail(401, 'INVALID_LOGIN_CODE', 'Código de acesso inválido, expirado ou já usado.');
        }
        return json({ accessToken, deviceId, expiresAt: new Date(expiresAt).toISOString() });
      }

      if (page && !url.search) return fail(400, 'LOGIN_SESSION_REQUIRED',
        'Abra esta página pela seção Open Finance do Katto. Se a tentativa anterior foi encerrada, volte ao app e inicie a entrada novamente.');
      const data = page ? { id: url.searchParams.get('request'), state: url.searchParams.get('state'), idToken: undefined }
        : await readBody(request, ['id', 'state', 'idToken']);
      const { id, state, idToken } = data;
      if (!uuid(id) || !token(state) || (idToken !== undefined && (config.provider !== 'firebase'
        || typeof idToken !== 'string' || !idToken))) return invalid();
      if (page && (url.searchParams.getAll('request').length !== 1 || url.searchParams.getAll('state').length !== 1
        || [...url.searchParams.keys()].some(key => key !== 'request' && key !== 'state'))) return invalid();
      if (page && config.provider === 'cloudflare-access' && !await allowedLoginEmailHash(await verify(request), config)) return denied();

      const stateHash = await tokenHash(state);
      const pending = 'client_id=? AND id=? AND state_hash=? AND expires_at>? AND code_hash IS NULL';
      if (page) {
        const session = await env.DB.prepare('SELECT device_name FROM app_email_login_sessions WHERE ' + pending)
          .bind(clientId, id, stateHash, now()).first<{ device_name: string }>();
        if (!session) return expired();
        return browserPage('', 200, { id, state, deviceName: session.device_name,
          firebaseKey: config.provider === 'firebase' ? env.FIREBASE_API_KEY?.trim() : undefined,
          googleProject: config.provider === 'firebase' && env.FIREBASE_GOOGLE_LOGIN === 'true' ? config.audience : undefined });
      }

      const emailHash = await allowedLoginEmailHash(await verify(request, idToken), config);
      if (!emailHash) return denied();
      const code = randomToken();
      const codeHash = await tokenHash(code);
      const ownerId = crypto.randomUUID();
      const time = now();
      // An existing explicit identity mapping wins. A first approval creates the
      // owner, mapping and code in one batch, only while the request is pending.
      const result = await env.DB.batch([
        env.DB.prepare(`INSERT INTO app_owners(client_id,id,created_at) SELECT ?,?,?
          WHERE EXISTS (SELECT 1 FROM app_email_login_sessions WHERE ${pending})
          AND NOT EXISTS (SELECT 1 FROM app_email_owners WHERE client_id=? AND email_hash=?)`)
          .bind(clientId, ownerId, time, clientId, id, stateHash, time, clientId, emailHash),
        env.DB.prepare(`INSERT INTO app_email_owners(client_id,email_hash,owner_id)
          SELECT client_id,?,id FROM app_owners WHERE client_id=? AND id=?`)
          .bind(emailHash, clientId, ownerId),
        env.DB.prepare(`UPDATE app_email_login_sessions SET
          owner_id=(SELECT owner_id FROM app_email_owners WHERE client_id=? AND email_hash=?),
          email_hash=?,code_hash=?,code_expires_at=MIN(expires_at,?) WHERE ${pending}`)
          .bind(clientId, emailHash, emailHash, codeHash, time + CODE_LIFETIME, clientId, id, stateHash, time),
      ]);
      if (result[2]?.meta.changes !== 1) return expired();
      const redirectUrl = 'katto://open-finance/login?request=' + id + '&state=' + state + '&code=' + code;
      return json({ redirectUrl });
    } catch (error) {
      const safe = error instanceof LoginError ? error
        : new LoginError(503, 'SERVICE_UNAVAILABLE', 'A entrada está temporariamente indisponível. Tente novamente.');
      return page ? browserPage(safe.message, safe.status) : json({ code: safe.code, error: safe.message }, safe.status);
    }
  } };
}

export async function cleanupEmailLogin(env: Env, now = Date.now()): Promise<void> {
  await env.DB.prepare(`DELETE FROM app_email_login_sessions WHERE rowid IN
    (SELECT rowid FROM app_email_login_sessions WHERE expires_at<=? LIMIT 500)`).bind(now).run();
}
