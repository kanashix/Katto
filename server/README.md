# Katto Connect Token server

Minimal Next.js App Router service for `POST /api/connect-token`. The Android app and the offline preview remain independent of this service.

**Authentication is intentionally unconfigured.** The user chose to prepare a protected route and configure login later. All real requests currently return `401`, even if Pluggy credentials are present. No public token-issuing fallback exists.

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

Eighteen tests cover authentication, impersonation, input/stream size, SDK argument order, token-only/no-store responses, secret-safe failures, limiter behavior and lazy singleton configuration using fake injected values. TypeScript checking and a production Next.js build passed. A real HTTP check confirmed `POST → 401/no-store` and `GET → 405`; static client bundles contained no credential-variable or SDK references.

No real Pluggy authentication, Connect Token issuance, widget connection or deployment was tested. The login adapter remains the explicit next step. See [validation](../docs/validation-connect-token.md).
