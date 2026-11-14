import assert from 'node:assert/strict';
import { test } from 'node:test';
import { inspect } from 'node:util';
import { ConnectTokenRequestError, requestConnectToken } from '../lib/request-connect-token';

const sensitiveDetail = 'CLIENT_SECRET=private-provider-detail';

function sanitizedError(error: unknown): error is ConnectTokenRequestError {
  assert(error instanceof ConnectTokenRequestError);
  assert(error.message.trim().length > 0);
  assert.doesNotMatch(inspect(error), /CLIENT_SECRET|private-provider-detail/);
  return true;
}

test('requests a Connect Token from the same-origin server with an empty JSON body', async () => {
  const controller = new AbortController();
  let calls = 0;
  const request: typeof fetch = async (url, options) => {
    calls += 1;
    assert.equal(url, '/api/connect-token');
    assert.equal(options?.method, 'POST');
    assert.equal(options?.credentials, 'same-origin');
    assert.equal(options?.cache, 'no-store');
    assert.equal(new Headers(options?.headers).get('Content-Type'), 'application/json');
    assert.equal(options?.body, JSON.stringify({}));
    assert.equal(options?.signal, controller.signal);
    return Response.json({ accessToken: 'test-connect-token' });
  };

  assert.equal(await requestConnectToken(controller.signal, request), 'test-connect-token');
  assert.equal(calls, 1);
});

test('validates with trim while preserving the original token and accepts the size boundary', async () => {
  for (const token of ['  test-connect-token  ', 'x'.repeat(16_384)]) {
    const request: typeof fetch = async () => Response.json({ accessToken: token });
    assert.equal(await requestConnectToken(new AbortController().signal, request), token);
  }
});

test('rejects missing, empty, malformed and oversized access tokens', async () => {
  const invalidPayloads = [
    null,
    [],
    'test-connect-token',
    {},
    { token: 'test-connect-token' },
    { accessToken: null },
    { accessToken: 123 },
    { accessToken: {} },
    { accessToken: '' },
    { accessToken: ' \n\t ' },
    { accessToken: 'x'.repeat(16_385) },
  ];
  for (const payload of invalidPayloads) {
    const request: typeof fetch = async () => Response.json(payload);
    await assert.rejects(requestConnectToken(new AbortController().signal, request), sanitizedError);
  }
});

test('invalid JSON yields a typed user error without exposing response contents', async () => {
  const request: typeof fetch = async () => new Response(`{${sensitiveDetail}`, {
    headers: { 'Content-Type': 'application/json' },
  });
  await assert.rejects(requestConnectToken(new AbortController().signal, request), sanitizedError);
});

test('authentication failures reject even if the response contains an access token', async () => {
  for (const status of [401, 403]) {
    const request: typeof fetch = async () => Response.json({
      accessToken: 'must-not-be-used', error: sensitiveDetail,
    }, { status });
    await assert.rejects(requestConnectToken(new AbortController().signal, request), (error) => {
      assert(sanitizedError(error));
      assert.match(error.message, /sess[aã]o|autentic|entre|login|acesso/i);
      return true;
    });
  }
});

test('rate limiting yields a retry message without exposing the server error', async () => {
  const request: typeof fetch = async () => Response.json({ error: sensitiveDetail }, { status: 429 });
  await assert.rejects(requestConnectToken(new AbortController().signal, request), (error) => {
    assert(sanitizedError(error));
    assert.match(error.message, /muitas|tentativ|aguard|limite|novamente/i);
    return true;
  });
});

test('other unsuccessful HTTP responses never return tokens or echo provider details', async () => {
  for (const status of [400, 404, 500, 502, 503]) {
    const request: typeof fetch = async () => Response.json({
      accessToken: 'must-not-be-used', error: sensitiveDetail,
    }, { status });
    await assert.rejects(requestConnectToken(new AbortController().signal, request), sanitizedError);
  }
});

test('network failures are replaced with a sanitized typed error', async () => {
  const failure = new TypeError(sensitiveDetail);
  const request: typeof fetch = async () => { throw failure; };
  await assert.rejects(requestConnectToken(new AbortController().signal, request), (error) => {
    assert(sanitizedError(error));
    assert.notEqual(error, failure);
    return true;
  });
});

test('cancellation preserves the original rejection so the caller can ignore stale requests', async () => {
  const controller = new AbortController();
  const abortError = new DOMException('The operation was aborted.', 'AbortError');
  const request: typeof fetch = async (_url, options) => {
    assert.equal(options?.signal, controller.signal);
    controller.abort();
    throw abortError;
  };
  await assert.rejects(requestConnectToken(controller.signal, request), (error) => {
    assert.equal(error, abortError);
    assert(!(error instanceof ConnectTokenRequestError));
    return true;
  });
});
