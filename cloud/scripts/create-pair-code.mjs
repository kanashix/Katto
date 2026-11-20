// Administrative CLI: requires the already-authorized Wrangler account.
// The code is written to a private file; only its hash is sent to D1.
import { spawnSync } from 'node:child_process';
import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { chmod, mkdtemp, open, rm } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { dirname, isAbsolute, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { tmpdir } from 'node:os';

const require = createRequire(import.meta.url);
const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const args = process.argv.slice(2);
const value = name => args[args.indexOf(name) + 1];
const output = args.includes('--out') ? value('--out') : '';
const ownerArgument = args.includes('--owner') ? value('--owner') : undefined;
const hours = args.includes('--hours') ? Number(value('--hours')) : 24;
const clientId = process.env.CLIENT_ID?.trim().toLowerCase();
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
if (!clientId || !uuid.test(clientId) || !isAbsolute(output) || !Number.isFinite(hours)
  || hours <= 0 || hours > 24 || ownerArgument && !uuid.test(ownerArgument)) {
  throw new Error('Use the server environment and --out /absolute/private/file [--owner UUID] [--hours 1..24].');
}
const wrangler = resolve(dirname(require.resolve('wrangler/package.json')), 'bin/wrangler.js');
const temporary = await mkdtemp(join(tmpdir(), 'katto-pair-'));
await chmod(temporary, 0o700);
async function execute(sql) {
  const path = join(temporary, 'operation.sql');
  const file = await open(path, 'w', 0o600);
  try { await file.writeFile(sql); } finally { await file.close(); }
  const result = spawnSync(process.execPath, [wrangler, 'd1', 'execute', 'katto-pluggy-inbox', '--remote', '--file', path, '--json'], {
    cwd: root, encoding: 'utf8', env: { ...process.env, WRANGLER_SEND_METRICS: 'false' }, maxBuffer: 1024 * 1024,
  });
  if (result.status !== 0) throw new Error('D1 operation failed; no provider output is displayed.');
  const responses = JSON.parse(result.stdout);
  if (!Array.isArray(responses) || responses.some(response => !response.success)) throw new Error('D1 rejected the operation.');
  return responses.flatMap(response => response.results ?? []);
}
try {
  // wx prevents overwriting a previous, still-valid authorization file.
  const outputFile = await open(output, 'wx', 0o600);
  let committed = false;
  try {
    const owners = await execute(`SELECT id FROM app_owners WHERE client_id='${clientId}' ORDER BY created_at;`);
    let ownerId = ownerArgument?.toLowerCase();
    if (ownerId && !owners.some(owner => owner.id === ownerId)) throw new Error('Requested owner does not exist.');
    if (!ownerId && owners.length > 1) throw new Error('Choose an owner explicitly; more than one exists.');
    ownerId ??= owners[0]?.id ?? randomUUID();
    const code = randomBytes(32).toString('base64url'), now = Date.now(), expires = now + hours * 60 * 60_000;
    const hash = createHash('sha256').update(code).digest('hex');
    await execute(`INSERT OR IGNORE INTO app_owners(client_id,id,created_at) VALUES('${clientId}','${ownerId}',${now});
      INSERT INTO app_pair_codes(client_id,code_hash,owner_id,expires_at) VALUES('${clientId}','${hash}','${ownerId}',${expires});`);
    const text = `Autorização de um aparelho Katto\n\nAbra Dados e privacidade → Open Finance no APK 0.4.0 e cole este código:\n\n${code}\n\nVálido até: ${new Date(expires).toISOString()} (UTC).\nUso único. Guarde este arquivo em local privado e apague-o depois de autorizar o aparelho.\nO código não é uma chave da Pluggy. As credenciais do fornecedor permanecem no servidor.\n`;
    await outputFile.writeFile(text); await outputFile.sync(); committed = true;
    console.log(JSON.stringify({ pairingCodeWritten: true, expiresAt: new Date(expires).toISOString(), secretDisplayed: false }));
  } finally {
    await outputFile.close();
    if (!committed) await rm(output, { force: true });
  }
} finally { await rm(temporary, { recursive: true, force: true }); }
