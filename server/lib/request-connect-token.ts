/** Client-safe HTTP boundary. Never import the server's Pluggy client here. */
export class ConnectTokenRequestError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'ConnectTokenRequestError';
  }
}

const unavailable = 'Não foi possível iniciar a conexão. Tente novamente mais tarde.';

export async function requestConnectToken(
  signal: AbortSignal,
  request: typeof fetch = fetch,
): Promise<string> {
  try {
    const response = await request('/api/connect-token', {
      method: 'POST',
      credentials: 'same-origin',
      cache: 'no-store',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({}),
      signal,
    });
    if (response.status === 401 || response.status === 403) {
      throw new ConnectTokenRequestError('É necessário entrar na sua conta para conectar. O login ainda não está disponível nesta versão.');
    }
    if (response.status === 429) {
      throw new ConnectTokenRequestError('Muitas tentativas de conexão. Aguarde um minuto e tente novamente.');
    }
    if (!response.ok) throw new ConnectTokenRequestError(unavailable);
    const data: unknown = await response.json();
    if (!data || typeof data !== 'object' || !('accessToken' in data)
      || typeof data.accessToken !== 'string' || !data.accessToken.trim()
      || data.accessToken.length > 16_384) {
      throw new ConnectTokenRequestError(unavailable);
    }
    return data.accessToken;
  } catch (error) {
    if (signal.aborted) throw error;
    if (error instanceof ConnectTokenRequestError) throw error;
    // JSON/network errors can contain response details. Never expose or log them.
    throw new ConnectTokenRequestError(unavailable);
  }
}
