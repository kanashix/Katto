// Run with Node's --env-file=../server/.env.local. No secret goes in argv/output.
import { spawnSync } from 'node:child_process';
import { createRequire } from 'node:module';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const require = createRequire(import.meta.url);
const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const wrangler = resolve(dirname(require.resolve('wrangler/package.json')), 'bin/wrangler.js');
const names = ['CLIENT_ID', 'CLIENT_SECRET', 'PLUGGY_WEBHOOK_SECRET'];
const values = Object.fromEntries(names.map(name => [name, process.env[name]]));
if (process.env.PLUGGY_WEBHOOK_PREVIOUS_SECRET) values.PLUGGY_WEBHOOK_PREVIOUS_SECRET = process.env.PLUGGY_WEBHOOK_PREVIOUS_SECRET;
if (names.some(name => typeof values[name] !== 'string' || !values[name])) {
  console.error('Missing server environment. No secrets were sent.');
  process.exitCode = 1;
} else {
  const result = spawnSync(process.execPath, [wrangler, 'secret', 'bulk'], {
    cwd: root,
    env: { ...process.env, WRANGLER_SEND_METRICS: 'false' },
    input: JSON.stringify(values), encoding: 'utf8', maxBuffer: 1024 * 1024,
  });
  // Provider output is deliberately not echoed: retain only an outcome flag.
  console.log(JSON.stringify({ secretsConfigured: result.status === 0, names, valuesDisplayed: false }));
  process.exitCode = result.status === 0 ? 0 : 1;
}
