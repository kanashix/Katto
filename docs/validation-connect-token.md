# Connect Token endpoint validation

Date: 2026-11-13. Scope: the new Next.js service in `server/`. Android and the offline preview were not changed.

## Completed locally

- Node.js 24.22.1; pinned Next.js 16.4.6 and `pluggy-sdk` 0.94.2.
- `pnpm test`: **18 passed**, zero failures, cancellations or skips.
- `pnpm typecheck`: passed, including a clean check without generated `.next` type files.
- `NEXT_TELEMETRY_DISABLED=1 pnpm build`: production build passed and registered `/api/connect-token` as a dynamic route.
- Production HTTP smoke check: `POST /api/connect-token` returned **401**, body `{ "error": "Authentication required." }`, and `Cache-Control: no-store`; `GET` returned **405**.
- Static client JavaScript/JSON/HTML contained no `CLIENT_ID`, `CLIENT_SECRET` or `pluggy-sdk` references.

Tests cover the real closed route, anonymous requests avoiding provider initialization, correct SDK argument order, verified user identity, impersonation, invalid/oversized input, no-store/token-only output, provider error sanitization, missing configuration, invalid provider output, authentication/limiter failures, rate-window behavior and lazy singleton reuse.

All credential values in tests are explicitly fake, injected objects. Tests did not change `process.env` credentials or read a real credential file. No request was sent to Pluggy authentication or token endpoints. The local smoke-test server was stopped afterward.

## Intentional next step

The user selected “Prepare the protected route; configure login later.” `getAuthenticatedUser` therefore returns `null` and every real token request remains unauthorized. Setting credentials alone does not enable issuance. When login is connected, use verified server identity and the provider's cookie/CSRF or bearer-token protections. Multi-instance deployments need a shared limiter.

Live Pluggy issuance, Pluggy Connect, reconnection/Item ownership, production hosting and deployment credentials remain untested/unconfigured. See [server setup](../server/README.md).

## GitHub Actions

The [Connect Token server run](https://github.com/kanashix/Katto/actions/runs/43529260745) passed for source commit [`7999ca4`](https://github.com/kanashix/Katto/commit/7999ca498fdf00d4ea68d3aa9ebf7e14530cd4b2). It installed locked dependencies, passed the 18 tests and TypeScript checks, and built without real Pluggy credentials.
