# Katto Connect Token server

Next.js App Router service for `POST /api/connect-token`, React Pluggy Connect at `/open-finance` and a durable `POST /api/webhooks/pluggy` receiver with an independent background worker. The Android app and the offline preview remain independent of this service.

**Connect Token authentication is intentionally unconfigured.** The user chose to prepare a protected route and configure login later. Token requests currently return `401`, even if Pluggy credentials are present. No public token-issuing fallback exists.

That statement applies to Connect Tokens. Webhooks use their own shared-secret authentication and remain `503` until configured. See [webhook setup, queue and worker](WEBHOOKS.md); no public webhook is registered or deployed automatically.

## Your credentials

Set `CLIENT_ID` and `CLIENT_SECRET` **yourself** in the server process environment or your deployment's secret manager. For local Next.js development, you may copy `.env.example` to `.env.local` and fill the two blank values there; Next.js exposes them to server code through `process.env`.

Do not paste actual values into chat, source files or Git. Do not use `NEXT_PUBLIC_CLIENT_ID`, `NEXT_PUBLIC_CLIENT_SECRET`, `next.config.env`, browser JavaScript, the Android app or its backups. `.env.local` is ignored by Git. This integration did not create or read a real credential file.

## Run locally

Requirements: Node.js `^22.23.4` or `>=24.22.1`, matching the pinned Pluggy SDK, and pnpm 11.25.0. Dependencies are locked in `pnpm-lock.yaml`.

```bash
cd server
pnpm install --frozen-lockfile --ignore-scripts
pnpm dev
```

Development binds only to `http://127.0.0.1:3001`. Production-style local verification:

```bash
pnpm test
pnpm typecheck
NEXT_TELEMETRY_DISABLED=1 pnpm build
NEXT_TELEMETRY_DISABLED=1 pnpm start
```

No Pluggy credentials are needed to build or run the mocked tests. The service is not deployed by these instructions.

## Open the widget

Visit [Open Finance](http://127.0.0.1:3001/open-finance) after starting the service. `components/OpenFinanceConnect.tsx` is a Client Component. Unlike the original snippet's default GET, its button calls **POST** `/api/connect-token` with `{}`, the current same-origin session and no HTTP caching. Loading, cancellation, a 20-second preparation timeout, errors and retries are explicit. No token is requested automatically on page load.

The package accesses `window` during import, so it is imported only inside the browser action, after an authorized token response. The token stays in transient React state and is discarded from that state when the attempt ends. It is never written to storage, source, logs or a URL. The SDK necessarily receives its own copy; this is not a promise of secure browser-memory erasure. Failed authorization does not load or contact the provider widget.

`includeSandbox` defaults to `true`, matching the requested example. The checkbox includes test institutions alongside real institutions; it does not make the flow sandbox-only. Turn it off for production. Both `onError` and `onLoadError` show fixed messages without logging SDK errors or financial objects. A failed chunk import also produces a retry action. The user must complete consent in Pluggy Connect; the Katto page collects no bank password.

`onSuccess` validates `item.id` and offers an optional `onConnected(itemId)` callback for future backend association. The route page deliberately supplies no persistence callback: **no Item-registration endpoint exists yet**, and the UI says that automatic import is unavailable. Before adding one, authenticate the caller and verify Item ownership server-side. SDK success alone does not mean financial data was imported. Closing after success cannot overwrite the success state.

[Official widget introduction](https://docs.pluggy.ai/en/docs/connect-widget/introduction), [environment settings](https://docs.pluggy.ai/en/docs/connect-widget/environments), [UI decisions](../docs/design/openfinance-widget.md).

Browser verification uses synthetic responses and blocks provider traffic:

```bash
pnpm exec playwright install --with-deps chromium
pnpm build
pnpm test:browser
```

The check starts and stops a local production server. Screenshots/report default to ignored `.qa/`; set `KATTO_QA_OUTPUT_DIR` to choose another output directory. It does not open a real bank connection or use the token previously shared in chat.

## Configure login later

Replace `lib/auth.ts#getAuthenticatedUser` with your real server-side session adapter. Return a stable, opaque user ID only after verifying the session. Never derive that ID directly from request JSON, query parameters or an unverified header.

If the chosen session uses cookies, add the session library's CSRF/SameSite or trusted-Origin protection before enabling token issuance; the supported empty-body POST is not itself CSRF protection. Configure HTTPS and production request limits for the hosting environment. The included limiter allows ten attempts per minute per verified user **per process**; multiple instances need a shared limiter.

The route does not accept `itemId`, arbitrary provider options, callbacks or webhooks from the client. This version creates new-connection tokens only. Reconnection requires a separate ownership check before adding support for an existing Item.

## Request and response

Once login is integrated, the frontend may send `{}`. A supplied `clientUserId` is optional and must match the verified session ID; a mismatch returns `403`. The server always uses its own verified identity.

```ts
const response = await fetch('/api/connect-token', {
  method: 'POST',
  credentials: 'same-origin', // Your chosen server session must already exist.
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({}),
});
if (!response.ok) throw new Error('Unable to open the bank connection.');
const { accessToken } = await response.json();
// Pass accessToken to Pluggy Connect. Never request CLIENT_ID or CLIENT_SECRET here.
```

Success contains only `{ "accessToken": "..." }`, with `Cache-Control: no-store`. Status codes: `400` invalid input, `401` no verified session, `403` mismatched identity, `413` body over 4 KiB, `415` unsupported body type, `429` rate limit, `503` missing configuration/unavailable local dependency and `502` provider failure. SDK errors are neither returned nor logged.

The current SDK signature is `createConnectToken(itemId?, options?)`, so the call is:

```ts
pluggy.createConnectToken(undefined, {
  clientUserId: authenticatedUser.id,
  avoidDuplicates: true,
});
```

The original object-first snippet does not match the pinned SDK. A lazy server-only singleton reuses its API Key cache; changing credentials requires restarting the server. [Official SDK](https://github.com/pluggyai/pluggy-node), [Pluggy authentication](https://docs.pluggy.ai/en/reference/authentication), [Next.js server-only boundaries](https://nextjs.org/docs/app/getting-started/server-and-client-components#preventing-environment-poisoning).

## Validation and limits

The webhook addition brings the current server suite to **74 passing tests**, including the existing 27 token/frontend tests. Its [validation report](../docs/validation-pluggy-webhooks.md) records durable acknowledgment, worker recovery, security boundaries and measured response times. The existing twelve UI checks remain separate from bank integration testing.

Twenty-seven tests cover the protected endpoint (18) and the client HTTP boundary (9), using fake injected values. They exercise authentication, impersonation, input/stream size, SDK argument order, token-only/no-store responses, secret-safe failures, limiter behavior, lazy singleton configuration, POST/response validation and request cancellation. TypeScript checking and a production Next.js build passed. Local HTTP confirmed `POST → 401/no-store` and `GET → 405`; static client bundles contained no `CLIENT_ID`, `CLIENT_SECRET` or server `pluggy-sdk` references. The widget intentionally has its own browser SDK.

Twelve browser checks passed with zero provider requests, including responsive layouts, keyboard/focus, real local 401/retry, cancellation/stale responses, sanitized failures and a blocked lazy import. A focus regression found during verification was fixed by restoring focus after React commits the enabled retry button.

No real Pluggy authentication, Connect Token issuance, widget consent or deployment was tested. The login adapter remains the explicit next step. See [endpoint validation](../docs/validation-connect-token.md) and [widget validation](../docs/validation-connect-widget.md).
