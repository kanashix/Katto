const SDK = 'https://cdn.pluggy.ai/pluggy-connect/v2.10.1/pluggy-connect.js';
const INTEGRITY = 'sha384-rDtJqPxBmZdyFCZ0p2es0NV3LAJtP1T7bhxJEKTYrz1QNNQVeOjf1AJX46jG6GDh';

const connectScript = String.raw`
(() => {
  'use strict';
  const ticket = new URLSearchParams(location.hash.slice(1)).get('ticket');
  history.replaceState(null, '', location.pathname);
  const status = document.getElementById('status'), start = document.getElementById('start');
  const returnToApp = document.getElementById('return-to-app');
  let browserToken, widget, itemId, finishing = false;
  let cancellation = 'idle';
  function message(text) { status.textContent = text; }
  async function post(path, data, authenticated) {
    const response = await fetch('/api/open-finance/connect-sessions/' + path, {
      method: 'POST', credentials: 'omit', cache: 'no-store', redirect: 'error',
      headers: { 'Content-Type': 'application/json', ...(authenticated ? {Authorization:'Bearer ' + browserToken} : {}) },
      body: JSON.stringify(data), signal: AbortSignal.timeout(20000)
    });
    if (!response.ok) throw new Error('connection request failed');
    return response.json();
  }
  async function cancel() {
    if (finishing || cancellation === 'pending' || cancellation === 'done') return;
    cancellation = 'pending';
    start.disabled = true;
    message('Encerrando a tentativa…');
    try {
      const result = await post('cancel', {}, true);
      cancellation = 'done';
      start.hidden = true;
      message(result.connected
        ? 'Autorização já confirmada. Volte ao Katto para sincronizar suas contas.'
        : 'Tentativa encerrada. Você pode abrir uma nova tentativa no Katto.');
      returnToApp.focus();
    } catch (_) {
      cancellation = 'retry';
      message('Não foi possível confirmar o cancelamento. Tente novamente ou volte ao Katto para verificar.');
      start.textContent = 'Tentar cancelar novamente';
      start.hidden = false;
      start.disabled = false;
      start.focus();
    }
  }
  async function complete() {
    finishing = true;
    start.disabled = true;
    start.hidden = true;
    message('Confirmando a autorização com segurança…');
    try {
      await post('complete', {itemId}, true);
    } catch (_) {
      message('A confirmação ainda não terminou. Volte ao Katto para verificar ou tente novamente.');
      start.textContent = 'Verificar novamente'; start.hidden = false; start.disabled = false;
      return;
    }
    message('Autorização confirmada. Volte ao Katto para sincronizar suas contas.');
    try { if (widget) await widget.destroy(); } catch (_) { /* The confirmation was already saved. */ }
  }
  function loadSdk() {
    return new Promise((resolve,reject) => {
      const script = document.createElement('script');
      script.src = '${SDK}'; script.integrity = '${INTEGRITY}'; script.crossOrigin = 'anonymous';
      function finish(loaded) {
        clearTimeout(deadline);
        script.onload = script.onerror = null;
        if (loaded) { resolve(); return; }
        script.remove();
        reject(new Error('Connect script failed to load.'));
      }
      const deadline = setTimeout(() => finish(false), 10_000);
      script.onload = () => finish(true);
      script.onerror = () => finish(false);
      document.head.appendChild(script);
    });
  }
  start.addEventListener('click', async () => {
    if (cancellation === 'retry') { await cancel(); return; }
    if (cancellation !== 'idle') return;
    if (itemId && browserToken) { await complete(); return; }
    start.disabled = true;
    message('Preparando a conexão…');
    let widgetResponded = false;
    try {
      const result = await post('bootstrap', {ticket}, false);
      browserToken = result.accessToken;
      await loadSdk();
      start.hidden = true;
      widget = new window.PluggyConnect({
        connectToken: result.connectToken, includeSandbox: false, forceOauthInBrowser: true,
        language: 'pt', countries: ['BR'],
        onSuccess: async (data) => {
          if (cancellation !== 'idle' || !data || !data.item || typeof data.item.id !== 'string') return;
          widgetResponded = true;
          itemId = data.item.id; await complete();
        },
        onError: () => {
          if (cancellation !== 'idle' || finishing) return;
          widgetResponded = true;
          message('A instituição não concluiu a conexão. Siga as orientações do Connect ou volte ao Katto.');
        },
        onClose: async () => {
          if (finishing || cancellation !== 'idle') return;
          widgetResponded = true;
          await cancel();
        },
        onLoadError: () => {
          if (cancellation !== 'idle' || finishing) return;
          widgetResponded = true;
          message('Não foi possível abrir o Connect. Confira a internet e inicie uma nova conexão no Katto.');
        }
      });
      await widget.init();
      if (!widgetResponded) message('Escolha sua instituição no Pluggy Connect.');
    } catch (_) {
      if (widgetResponded) return;
      start.hidden = true;
      message('Não foi possível preparar esta tentativa. Volte ao Katto e abra uma nova conexão.');
    }
  });
  if (!ticket || !/^[A-Za-z0-9_-]{43}$/.test(ticket)) {
    start.hidden = true;
    message('Abra esta página pelo botão Conectar banco no aplicativo Katto.');
  }
})();`;

/** This page receives a single-session capability, never the app's device token. */
export function connectPortal(oauthReturn = false): Response {
  const nonce = crypto.randomUUID().replaceAll('-', '');
  const script = oauthReturn ? "history.replaceState(null,'',location.pathname);" : connectScript;
  const status = `<p class="status" id="status" role="status" aria-live="polite">${oauthReturn ? 'A autorização pode levar alguns instantes. Volte ao app e toque em Verificar conexão.' : 'Continue para selecionar sua instituição e acompanhar a autorização.'}</p>`;
  const html = `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="theme-color" content="#FFF3C3">
<title>Conectar banco · Katto</title><style>
@font-face{font-family:Satoshi;src:url('/open-finance/font.woff2') format('woff2');font-weight:300 900;font-display:swap}
:root{--space-1:4px;--space-2:8px;--space-3:16px;--space-4:24px;--space-5:32px;--space-6:48px;--space-7:64px;color:#032F32;background:#FFF3C3;font-family:Satoshi,system-ui,sans-serif}
*{box-sizing:border-box}body{margin:0;padding:var(--space-4)}main{max-width:520px;margin:var(--space-6) auto}
.brand{font-size:28px;font-weight:700;color:#04704E}h1{font-size:36px;line-height:1.15;letter-spacing:-.03em;margin:var(--space-5) 0 var(--space-3)}
p{font-size:16px;line-height:1.6;margin:0 0 var(--space-4)}.status{padding:var(--space-4);background:#DEE9E3;border-radius:16px;min-height:96px}
button,.return{display:flex;justify-content:center;align-items:center;width:100%;min-height:52px;padding:var(--space-3);border-radius:16px;font:inherit;font-weight:700;cursor:pointer}
button{border:0;background:#04704E;color:#FFF3C3}.return{color:#032F32;background:transparent;border:1px solid #04704E;text-decoration:none;margin-top:var(--space-3)}
button:disabled{background:#DEE9E3;color:#032F32}button:focus-visible,a:focus-visible{outline:3px solid #04704E;outline-offset:4px}[hidden]{display:none!important}
.return + .status{margin-top:var(--space-4)}
#start[hidden]:disabled{display:flex!important;visibility:hidden}
a{color:#04704E;text-underline-offset:4px}.small{font-size:13px;margin-top:var(--space-5)}::selection{background:#04704E;color:#FFF3C3}
</style></head><body><main><div class="brand">Katto</div><h1>${oauthReturn ? 'Volte ao Katto' : 'Conecte seu banco'}</h1>
<p>${oauthReturn ? 'O aplicativo verifica a autorização no servidor antes de mostrar suas contas.' : 'Você escolhe a instituição e autoriza o compartilhamento pelo Pluggy Connect. O Katto consulta suas contas e transações.'}</p>
${oauthReturn ? status : '<button id="start" type="button">Continuar para o banco</button>'}
<a class="return" id="return-to-app" href="katto://open-finance/complete">Voltar ao Katto</a>
${oauthReturn ? '' : status + '<p class="small">Se seus bancos estão no <a href="https://meu.pluggy.ai" target="_blank" rel="noopener noreferrer">Meu Pluggy</a>, selecione MeuPluggy na próxima etapa. A disponibilidade depende da sua conta Pluggy.</p>'}
</main><script nonce="${nonce}">${script}</script></body></html>`;
  return new Response(html, { headers: {
    'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store', 'Referrer-Policy': 'no-referrer',
    'X-Content-Type-Options': 'nosniff', 'X-Frame-Options': 'DENY',
    'Content-Security-Policy': `default-src 'none'; script-src 'nonce-${nonce}' https://cdn.pluggy.ai; style-src 'unsafe-inline'; font-src 'self'; connect-src 'self' https://*.pluggy.ai; frame-src https://connect.pluggy.ai; img-src 'self' data: https://*.pluggy.ai; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
    'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
  } });
}
