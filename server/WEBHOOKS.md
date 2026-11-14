# Pluggy webhooks

`POST /api/webhooks/pluggy` receives `item/created`, `item/updated` and `item/error`. It validates the notification and commits a durable SQLite signal before returning `202 { "received": true }`. A duplicate already stored returns `200`. Heavy work runs in a separate worker, never in the HTTP handler.

The route is closed with `503` until its configuration is complete. Webhook machine authentication is independent of the still-unconfigured Katto user login. No public endpoint exposes the internal queue or Item observations.

## Configure the server yourself

Fill these values **yourself** in the server process environment or ignored `server/.env.local`. Do not paste real values into chat, source or Git; never use a `NEXT_PUBLIC_` prefix.

| Variable | Purpose |
| --- | --- |
| `CLIENT_ID` | Your application's UUID; checked against every notification. |
| `CLIENT_SECRET` | Your Pluggy secret, used only by the background worker's server SDK. |
| `PLUGGY_WEBHOOK_SECRET` | An independent random secret, 32–256 characters, matching the registered webhook header. |
| `PLUGGY_WEBHOOK_PREVIOUS_SECRET` | Optional old secret during rotation; blank otherwise. |
| `PLUGGY_WEBHOOK_DB_PATH` | Absolute path to a dedicated SQLite file on a private **persistent local volume**, shared by Next and the worker. |

Use a dedicated file, for example `/var/lib/katto/pluggy-webhooks.sqlite`, with write access for the service user. The inbox creates new private directories with mode `0700` and its database with `0600`; it does not change permissions of existing parent directories. It stores event identifiers and lifecycle metadata, without bank balances, transactions, passwords, full Item objects or raw error messages. The Android database and backups are separate.

This implementation is for one host with persistent local storage. An ephemeral container, `/tmp`, independent disks on multiple hosts or a network filesystem is **not** a supported durable queue deployment. For those environments, replace the inbox with a shared durable queue/database before registering this receiver. Do not acknowledge production events on disposable storage.

## Register the webhook

Register a public HTTPS URL ending in `/api/webhooks/pluggy` through **`POST /webhooks`**, with the header `X-Pluggy-Webhook-Secret` set to the same value as `PLUGGY_WEBHOOK_SECRET`. Subscribe to each of the three supported events. No registration or deployment is performed by this project change.

For example, from a trusted server process using the existing SDK client:

```ts
const headers = {
  'X-Pluggy-Webhook-Secret': process.env.PLUGGY_WEBHOOK_SECRET!,
};
for (const event of ['item/created', 'item/updated', 'item/error'] as const) {
  await pluggy.createWebhook(event, 'https://YOUR_PUBLIC_HOST/api/webhooks/pluggy', headers);
}
```

Replace the host and configure the secret yourself; do not run the example unchanged. Pluggy rejects `localhost` as a registered URL. An Item or Connect Token's `webhookUrl` does **not** carry custom headers and will fail this receiver's authentication. The current documentation supports a shared-secret header, not a documented HMAC scheme; this implementation does not invent a signature protocol. `clientId` is an additional application check and is not sufficient authentication on its own. [Official verification and delivery guide](https://docs.pluggy.ai/en/docs/developer-tools/webhooks-ref).

For rotation, first set the new current secret and the old `PLUGGY_WEBHOOK_PREVIOUS_SECRET`, update the registered webhook header through the server API, verify delivery, then remove the old secret. Authentication failures (`401`) are not automatically retried by Pluggy.

## Run the asynchronous worker

From `server/`, after installing dependencies:

```bash
pnpm webhooks:worker
```

Run Next and this worker under a process supervisor that restarts failures. Both must receive the same application ID and absolute database path. The worker command loads `.env.local` if it exists; production environment variables can be supplied by the supervisor. It does not automatically load Next's other `.env.production*` files.

The worker claims one signal at a time, refetches `GET /items/{itemId}` through `pluggy-sdk` and atomically stores only a lifecycle observation with the completed job. All three event handlers use the current provider state; a payload's `error.message` or `clientUserId` is never trusted or stored. An authoritative Item business error can be recorded successfully; it is distinct from a processing failure.

Observations include status, execution status, a bounded error code, provider update timestamp and observation time. They establish **no Katto user ownership**, and no financial import is implemented. Associating an Item with a user still requires authenticated server-side ownership checks.

Leases expire after two minutes and fence old workers. Concurrent workers cannot hold the same Item while its lease is active. Older provider timestamps do not overwrite a newer observation. Transient failures back off from 5 seconds, doubling to a maximum of 5 minutes; jobs stop after five attempts. Provider `404` is terminal. Queue storage failures stop the worker with the lease intact for recovery.

The worker applies a 20-second processing timeout. The SDK does not expose cancellation here: an underlying read-only request may continue, but late results cannot write a projection. This timeout is separate from the acknowledgment deadline.

Operator commands use aggregate counts, without logging payloads:

```bash
pnpm webhooks:worker --stats
pnpm webhooks:worker --once
pnpm webhooks:worker --retry-dead EVENT_UUID
```

Fix the underlying cause before retrying a dead job. Only an explicit retry resets its attempts; duplicate HTTP delivery does not revive it. `--retry-dead` is scoped to the configured application and does not contact Pluggy. Monitor dead counts and disk space. Completed identifiers and observations are retained; automatic retention cleanup is not implemented. Back up the queue using a consistent SQLite backup/snapshot, rather than copying a live database file without its WAL.

## Response timing and failures

The requested target is **less than five seconds**. The handler has a two-second streaming-body deadline, a 64 KiB body limit, a 250 ms SQLite lock timeout and no provider calls. Return codes include `400` invalid/conflicting event, `401` bad secret, `403` different application, `408` stalled body, `413` oversized body, `415` non-JSON and `503` temporary configuration/storage failure. Unsupported event types are authenticated, checked for the application and acknowledged as ignored without queueing.

The current official Pluggy documentation gives a ten-second delivery window; this implementation keeps the user's stricter target. Pluggy does not retry `400/401/403/404/405`, and uses bounded retries for other non-2xx outcomes. Temporary failures therefore receive `503`, never a false success. [Delivery rules](https://docs.pluggy.ai/en/reference/webhooks).

Local timing tests verify the target, but filesystem stalls, event-loop backlog and hosting conditions can exceed it. Validate the deployed receiver under representative load before registering live traffic. See [validation and measured timings](../docs/validation-pluggy-webhooks.md).
