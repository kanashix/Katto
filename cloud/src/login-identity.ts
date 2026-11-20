import { createRemoteJWKSet, importX509, jwtVerify, type JWTVerifyGetKey } from 'jose';
import { tokenHash } from './device-auth';
import type { Env } from './types';

type LoginConfig =
  | { provider: 'cloudflare-access'; issuer: string; audience: string; emailHash: string }
  | { provider: 'firebase'; issuer: string; audience: string; emailHash: string };

export type VerifyLoginIdentity = (request: Request, idToken?: string) => Promise<string | null>;

export function getEmailLoginConfig(env: Env): LoginConfig | null {
  const emailHash = env.AUTH_ALLOWED_EMAIL_SHA256?.trim().toLowerCase() ?? '';
  if (!/^[a-f0-9]{64}$/.test(emailHash)) return null;
  if (env.AUTH_PROVIDER === 'cloudflare-access') {
    const host = env.AUTH_TEAM_DOMAIN?.trim().toLowerCase().replace(/^https:\/\//, '').replace(/\/$/, '') ?? '';
    const audience = env.AUTH_AUDIENCE?.trim() ?? '';
    if (!/^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.cloudflareaccess\.com$/.test(host)
      || !/^[a-fA-F0-9]{64}$/.test(audience)) return null;
    return { provider: env.AUTH_PROVIDER, issuer: `https://${host}`, audience, emailHash };
  }
  if (env.AUTH_PROVIDER === 'firebase') {
    const project = env.FIREBASE_PROJECT_ID?.trim() ?? '';
    if (!/^[a-z][a-z0-9-]{4,28}[a-z0-9]$/.test(project)
      || !/^AIza[A-Za-z0-9_-]{35}$/.test(env.FIREBASE_API_KEY?.trim() ?? '')) return null;
    return { provider: env.AUTH_PROVIDER, issuer: `https://securetoken.google.com/${project}`, audience: project, emailHash };
  }
  return null;
}

export async function allowedLoginEmailHash(email: string | null, config: LoginConfig): Promise<string | null> {
  const normalized = email?.trim().toLowerCase();
  if (!normalized || normalized.length > 254 || !/^[^\s@]+@[^\s@]+$/.test(normalized)) return null;
  const hash = await tokenHash(normalized);
  let mismatch = 0;
  for (let i = 0; i < hash.length; i++) mismatch |= hash.charCodeAt(i) ^ config.emailHash.charCodeAt(i);
  return mismatch === 0 ? hash : null;
}

const GOOGLE_CERTIFICATES = 'https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com';
let googleKeys: { expiresAt: number; keys: Map<string, CryptoKey> } | undefined;
let accessKeys: { issuer: string; resolve: JWTVerifyGetKey } | undefined;

const resolveFirebaseKey: JWTVerifyGetKey = async ({ kid }) => {
  if (!kid || !/^[A-Za-z0-9_-]{1,100}$/.test(kid)) throw new Error('Invalid signing key id');
  const time = Date.now();
  if (!googleKeys || googleKeys.expiresAt <= time) {
    const response = await fetch(GOOGLE_CERTIFICATES, {
      redirect: 'manual', signal: AbortSignal.timeout(2500),
    });
    if (!response.ok) throw new Error('Could not load public keys');
    const certificates = await response.json<Record<string, string>>();
    const keys = new Map<string, CryptoKey>();
    for (const [keyId, certificate] of Object.entries(certificates)) {
      keys.set(keyId, await importX509(certificate, 'RS256'));
    }
    const maxAge = /(?:^|,)\s*max-age=(\d+)(?:,|$)/i.exec(response.headers.get('Cache-Control') ?? '');
    const age = Number(response.headers.get('Age') ?? 0);
    const seconds = Math.max(0, Number(maxAge?.[1] ?? 0) - age);
    googleKeys = { expiresAt: time + seconds * 1000, keys };
  }
  const key = googleKeys.keys.get(kid);
  if (!key) throw new Error('Unknown signing key id');
  return key;
};

function resolveAccessKeys(issuer: string): JWTVerifyGetKey {
  if (accessKeys?.issuer === issuer) return accessKeys.resolve;
  const resolve = createRemoteJWKSet(new URL('/cdn-cgi/access/certs', issuer), { timeoutDuration: 2500 });
  accessKeys = { issuer, resolve };
  return resolve;
}

export function createLoginIdentityVerifier(
  config: LoginConfig, now: () => number = Date.now, resolveKey?: JWTVerifyGetKey,
): VerifyLoginIdentity {
  const keys = resolveKey ?? (config.provider === 'firebase' ? resolveFirebaseKey : resolveAccessKeys(config.issuer));
  return async (request, idToken) => {
    const token = config.provider === 'cloudflare-access' ? request.headers.get('Cf-Access-Jwt-Assertion') : idToken;
    if (!token || token.length > 8192) return null;
    try {
      const { payload, protectedHeader } = await jwtVerify(token, keys, {
        algorithms: ['RS256'], issuer: config.issuer, audience: config.audience,
        currentDate: new Date(now()), requiredClaims: ['exp', 'sub', 'email'],
      });
      if (!protectedHeader.kid || typeof payload.sub !== 'string' || !payload.sub || typeof payload.email !== 'string') return null;
      if (config.provider === 'firebase') {
        const seconds = Math.floor(now() / 1000);
        if (payload.aud !== config.audience || payload.email_verified !== true || payload.sub.length > 128
          || typeof payload.iat !== 'number' || payload.iat > seconds
          || typeof payload.auth_time !== 'number' || payload.auth_time > seconds) return null;
      }
      return payload.email;
    } catch {
      return null;
    }
  };
}
