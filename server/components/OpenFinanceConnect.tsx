'use client';

import { useEffect, useRef, useState } from 'react';
import type { ComponentType } from 'react';
import type { PluggyConnect as PluggyConnectComponent } from 'react-pluggy-connect';
import { ConnectTokenRequestError, requestConnectToken } from '../lib/request-connect-token';

type Widget = typeof PluggyConnectComponent;
type WidgetProps = Parameters<Widget>[0];
type State =
  | { kind: 'idle' | 'loading' | 'closed' | 'success' }
  | { kind: 'open'; token: string; Widget: ComponentType<WidgetProps>; attempt: number }
  | { kind: 'error'; message: string };

export interface OpenFinanceConnectProps {
  /** Receive only the Item ID. Persist it through an authenticated ownership-checking backend. */
  onConnected?: (itemId: string) => void | Promise<void>;
}

export default function OpenFinanceConnect({ onConnected }: OpenFinanceConnectProps) {
  const [state, setState] = useState<State>({ kind: 'idle' });
  const [includeSandbox, setIncludeSandbox] = useState(true);
  const attempt = useRef(0);
  const controller = useRef<AbortController | null>(null);
  const terminal = useRef(false);
  const connectButton = useRef<HTMLButtonElement>(null);
  const restoreFocus = useRef(false);

  useEffect(() => () => {
    attempt.current += 1;
    controller.current?.abort();
  }, []);

  useEffect(() => {
    if (restoreFocus.current && state.kind !== 'loading' && state.kind !== 'open') {
      // Run after React commits the enabled button; a frame scheduled before
      // that commit can try to focus a still-disabled element and lose focus.
      connectButton.current?.focus();
      restoreFocus.current = false;
    }
  }, [state.kind]);

  function finish(next: State) {
    terminal.current = true;
    controller.current?.abort();
    restoreFocus.current = true;
    setState(next); // Drop the short-lived token and unmount the provider widget.
  }

  async function connect() {
    const current = ++attempt.current;
    controller.current?.abort();
    const request = new AbortController();
    controller.current = request;
    terminal.current = false;
    setState({ kind: 'loading' });
    const timeout = setTimeout(() => {
      if (attempt.current !== current || terminal.current) return;
      attempt.current += 1;
      finish({ kind: 'error', message: 'A conexão demorou mais que o esperado. Confira sua internet e tente novamente.' });
    }, 20_000);
    try {
      // The package reads window on import. Load it only in this browser action,
      // after authorization; a 401 never loads or contacts the provider widget.
      const token = await requestConnectToken(request.signal);
      if (request.signal.aborted || attempt.current !== current) return;
      const { PluggyConnect } = await import('react-pluggy-connect');
      if (request.signal.aborted || attempt.current !== current) return;
      setState({ kind: 'open', token, Widget: PluggyConnect, attempt: current });
    } catch (error) {
      if (request.signal.aborted || attempt.current !== current) return;
      finish({ kind: 'error', message: error instanceof ConnectTokenRequestError
        ? error.message : 'Não foi possível abrir a conexão. Tente novamente.' });
    } finally {
      clearTimeout(timeout);
    }
  }

  const busy = state.kind === 'loading' || state.kind === 'open';
  const active = (id: number) => attempt.current === id && !terminal.current;

  return (
    <section className="connection" aria-labelledby="connection-title" aria-busy={busy}>
      <div className="connection-intro">
        <svg className="connection-icon" width="48" height="48" viewBox="0 0 48 48" fill="none" aria-hidden="true">
          <path d="M9 20 24 10l15 10M12 22v14m8-14v14m8-14v14m8-14v14M9 39h30" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
        <h2 id="connection-title">Suas contas, com sua permissão</h2>
        <p>Escolha a instituição e revise os dados que deseja compartilhar no ambiente da Pluggy.</p>
      </div>

      <label className="sandbox-choice">
        <input type="checkbox" checked={includeSandbox} disabled={busy}
          onChange={(event) => setIncludeSandbox(event.target.checked)} aria-describedby="sandbox-help" />
        <span>Incluir instituições de teste</span>
      </label>
      <p id="sandbox-help" className="secondary">Também mostra bancos fictícios para testar o fluxo. A opção não limita a lista aos bancos de teste.</p>

      <div className="connection-status" role={state.kind === 'error' ? 'alert' : 'status'} aria-live="polite" aria-atomic="true">
        {state.kind === 'idle' && <p>A conexão é opcional. Você poderá revisar o consentimento antes de autorizar.</p>}
        {state.kind === 'loading' && <p>Preparando a conexão…</p>}
        {state.kind === 'open' && <p>Conclua a autorização na janela da Pluggy.</p>}
        {state.kind === 'closed' && <p>Janela fechada. Inicie uma nova conexão quando quiser.</p>}
        {state.kind === 'error' && <p>{state.message}</p>}
        {state.kind === 'success' && <p>Conexão autorizada. A importação automática para o Katto ainda não está disponível.</p>}
      </div>

      <div className="connection-actions">
        <button className="primary-button" type="button" ref={connectButton} onClick={connect} disabled={busy}>
          {busy ? 'Conectando…' : state.kind === 'error' ? 'Tentar novamente' : 'Conectar instituição'}
        </button>
        {busy && <button className="quiet-button" type="button" onClick={() => {
          attempt.current += 1;
          finish({ kind: 'closed' });
        }}>Cancelar</button>}
      </div>

      {state.kind === 'open' && <state.Widget
        key={state.attempt}
        connectToken={state.token}
        includeSandbox={includeSandbox}
        onSuccess={async ({ item }) => {
          if (!active(state.attempt)) return;
          terminal.current = true; // A later onClose cannot erase this result.
          if (!item || typeof item.id !== 'string' || !item.id.trim()) {
            finish({ kind: 'error', message: 'Não foi possível confirmar a instituição. Tente novamente.' });
            return;
          }
          finish({ kind: 'success' });
          try { await onConnected?.(item.id); }
          catch {
            if (attempt.current === state.attempt) finish({ kind: 'error', message: 'A autorização foi concluída, mas não foi possível finalizar no aplicativo.' });
          }
        }}
        onError={() => { if (active(state.attempt)) finish({ kind: 'error', message: 'A instituição não concluiu a conexão. Tente novamente.' }); }}
        onLoadError={() => { if (active(state.attempt)) finish({ kind: 'error', message: 'Não foi possível carregar a janela de conexão. Confira sua internet e tente novamente.' }); }}
        onClose={() => { if (active(state.attempt)) finish({ kind: 'closed' }); }}
      />}
    </section>
  );
}
