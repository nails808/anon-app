import PANEL_HTML from './panel.html';

export interface Env {
  DB: D1Database;
  DEVICE_SECRET: string;
  OPERATOR_TOKEN: string;
  ALLOWED_ORIGINS?: string;
}

const ONLINE_MS = 45_000;
const SESSION_DAYS = 30;
// Browser origins allowed to call the auth API cross-origin: the
// production site plus local Angular dev servers. Operators can add
// more via the ALLOWED_ORIGINS variable.
const DEFAULT_ALLOWED_ORIGINS = [
  'https://anonapp.online',
  'https://www.anonapp.online',
  'http://localhost:4200',
  'http://127.0.0.1:4200',
  'http://localhost:4300',
  'http://127.0.0.1:4300',
];
const JOB_TTL_MS = 24 * 60 * 60 * 1000;
const JOB_CLAIM_TTL_MS = 5 * 60 * 1000;
const JOB_MAX_ATTEMPTS = 5;
const MAX_META_CHARS = 16_384;
const MAX_JOB_ARGS_CHARS = 18_000_000;
const MAX_RESULT_CHARS = 18_000_000;
const DUMMY_PASSWORD_HASH =
  'pbkdf2$100000$00000000000000000000000000000000$0000000000000000000000000000000000000000000000000000000000000000';

class HttpError extends Error {
  readonly status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

function constantTimeEqual(a: string, b: string): boolean {
  const ac = new TextEncoder().encode(a);
  const bc = new TextEncoder().encode(b);
  let diff = ac.length ^ bc.length;
  const len = Math.max(ac.length, bc.length);
  for (let i = 0; i < len; i++) {
    const av = i < ac.length ? ac[i] : 0;
    const bv = i < bc.length ? bc[i] : 0;
    diff |= av ^ bv;
  }
  return diff === 0;
}

function secretEquals(value: string | null, expected: string | undefined): boolean {
  if (!expected || value == null) return false;
  return constantTimeEqual(value, expected);
}

function corsHeaders(req: Request, env: Env): HeadersInit {
  const origin = req.headers.get('Origin');
  if (!origin) return {};
  let selfOrigin = '';
  try {
    selfOrigin = new URL(req.url).origin;
  } catch {
    selfOrigin = '';
  }
  const configured = (env.ALLOWED_ORIGINS || '')
    .split(',')
    .map((value) => value.trim())
    .filter(Boolean);
  const allowed = [selfOrigin, ...DEFAULT_ALLOWED_ORIGINS, ...configured].includes(origin);
  return {
    ...(allowed ? { 'Access-Control-Allow-Origin': origin } : {}),
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Headers':
      'Content-Type, X-Device-Secret, X-Operator-Token, Authorization',
    Vary: 'Origin',
  };
}

function json(data: unknown, status = 200, req?: Request, env?: Env): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      'Content-Type': 'application/json',
      ...(req && env ? corsHeaders(req, env) : {}),
    },
  });
}

function html(body: string, status = 200): Response {
  return new Response(body, {
    status,
    headers: {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store',
      'Content-Security-Policy':
        "script-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; " +
        "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; " +
        "font-src 'self' https://fonts.gstatic.com; " +
        "img-src 'self' data: blob:; media-src 'self' data: blob:; " +
        "connect-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'",
      'X-Content-Type-Options': 'nosniff',
      'Referrer-Policy': 'no-referrer',
    },
  });
}

function deviceOk(req: Request, env: Env): boolean {
  return secretEquals(req.headers.get('X-Device-Secret'), env.DEVICE_SECRET);
}

function operatorOk(req: Request, env: Env): boolean {
  if (!env.OPERATOR_TOKEN) return false;
  return (
    secretEquals(req.headers.get('X-Operator-Token'), env.OPERATOR_TOKEN) ||
    secretEquals(bearerToken(req), env.OPERATOR_TOKEN)
  );
}

function bearerToken(req: Request): string | null {
  const auth = req.headers.get('Authorization') || '';
  return auth.startsWith('Bearer ') ? auth.slice(7).trim() || null : null;
}

async function readJsonObject(req: Request): Promise<Record<string, unknown>> {
  let value: unknown;
  try {
    value = await req.json();
  } catch {
    throw new HttpError(400, 'invalid JSON body');
  }
  if (!value || typeof value !== 'object' || Array.isArray(value)) {
    throw new HttpError(400, 'JSON body must be an object');
  }
  return value as Record<string, unknown>;
}

function reqString(body: Record<string, unknown>, key: string, max = 1024): string {
  const value = body[key];
  if (typeof value !== 'string') throw new HttpError(400, `${key} is required`);
  const trimmed = value.trim();
  if (!trimmed || trimmed.length > max) throw new HttpError(400, `invalid ${key}`);
  return trimmed;
}

function optString(
  body: Record<string, unknown>,
  key: string,
  max = 1024,
): string | undefined {
  const value = body[key];
  if (value === undefined || value === null) return undefined;
  if (typeof value !== 'string') throw new HttpError(400, `invalid ${key}`);
  const trimmed = value.trim();
  if (trimmed.length > max) throw new HttpError(400, `invalid ${key}`);
  return trimmed || undefined;
}

function reqPassword(body: Record<string, unknown>, key: string, max = 128): string {
  const value = body[key];
  if (typeof value !== 'string' || value.length === 0 || value.length > max) {
    throw new HttpError(400, `invalid ${key}`);
  }
  return value;
}

function optBool(body: Record<string, unknown>, key: string, fallback = false): boolean {
  const value = body[key];
  if (value === undefined) return fallback;
  if (typeof value !== 'boolean') throw new HttpError(400, `invalid ${key}`);
  return value;
}

function validateId(value: string, label: string): string {
  if (!value || value.length > 128 || !/^[A-Za-z0-9][A-Za-z0-9._:-]*$/.test(value)) {
    throw new HttpError(400, `invalid ${label}`);
  }
  return value;
}

function safeJsonParse<T>(text: string | null | undefined, fallback: T): T {
  if (!text) return fallback;
  try {
    return JSON.parse(text) as T;
  } catch {
    return fallback;
  }
}

function parseLimit(url: URL, defaultLimit: number, maxLimit: number): number {
  const raw = url.searchParams.get('limit');
  if (raw == null) return defaultLimit;
  const value = Number(raw);
  if (!Number.isFinite(value)) throw new HttpError(400, 'invalid limit');
  return Math.min(maxLimit, Math.max(1, Math.trunc(value)));
}

function parseOffset(url: URL): number {
  const raw = url.searchParams.get('offset');
  if (raw == null) return 0;
  const value = Number(raw);
  if (!Number.isFinite(value)) throw new HttpError(400, 'invalid offset');
  return Math.max(0, Math.trunc(value));
}

function normalizeEmail(email: string): string {
  return email.trim().toLowerCase();
}

function validEmail(email: string): boolean {
  return email.length <= 254 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
}

function passwordPolicyError(password: string): string | null {
  if (password.length < 8) return 'Use at least 8 characters';
  if (!/[A-Z]/.test(password)) return 'Include at least one uppercase letter';
  if (!/[a-z]/.test(password)) return 'Include at least one lowercase letter';
  if (!/[^A-Za-z0-9\s]/.test(password)) return 'Include at least one special character';
  return null;
}

async function sha256Hex(value: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

function hexToBytes(hex: string): Uint8Array | null {
  if (!hex || hex.length % 2 !== 0 || !/^[0-9a-f]*$/i.test(hex)) return null;
  const bytes = new Uint8Array(hex.length / 2);
  for (let i = 0; i < bytes.length; i++) {
    bytes[i] = Number.parseInt(hex.slice(i * 2, i * 2 + 2), 16);
  }
  return bytes;
}

async function hashPassword(password: string): Promise<string> {
  const iterations = 100_000;
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const key = await crypto.subtle.importKey(
    'raw',
    new TextEncoder().encode(password),
    'PBKDF2',
    false,
    ['deriveBits'],
  );
  const bits = await crypto.subtle.deriveBits(
    { name: 'PBKDF2', salt, iterations, hash: 'SHA-256' },
    key,
    256,
  );
  const saltHex = [...salt].map((b) => b.toString(16).padStart(2, '0')).join('');
  const hashHex = [...new Uint8Array(bits)].map((b) => b.toString(16).padStart(2, '0')).join('');
  return `pbkdf2$${iterations}$${saltHex}$${hashHex}`;
}

async function verifyPassword(password: string, stored: string): Promise<boolean> {
  const parts = stored.split('$');
  if (parts.length !== 4 || parts[0] !== 'pbkdf2') return false;
  const iterations = Number(parts[1]);
  if (!Number.isInteger(iterations) || iterations < 1000 || iterations > 1_000_000) {
    return false;
  }
  const salt = hexToBytes(parts[2]);
  const expected = hexToBytes(parts[3]);
  if (!salt || !expected || salt.length === 0 || expected.length === 0) return false;

  try {
    const key = await crypto.subtle.importKey(
      'raw',
      new TextEncoder().encode(password),
      'PBKDF2',
      false,
      ['deriveBits'],
    );
    const bits = await crypto.subtle.deriveBits(
      { name: 'PBKDF2', salt, iterations, hash: 'SHA-256' },
      key,
      expected.length * 8,
    );
    const actual = new Uint8Array(bits);
    if (actual.length !== expected.length) return false;
    let diff = 0;
    for (let i = 0; i < actual.length; i++) diff |= actual[i] ^ expected[i];
    return diff === 0;
  } catch {
    return false;
  }
}

async function createSession(env: Env, userId: string, remember: boolean): Promise<string> {
  const token = crypto.randomUUID() + crypto.randomUUID().replace(/-/g, '');
  const tokenHash = await sha256Hex(token);
  const now = Date.now();
  const days = remember ? SESSION_DAYS : 1;
  const expires = now + days * 24 * 60 * 60 * 1000;
  await env.DB.prepare(
    `INSERT INTO sessions (token, user_id, expires_at, created_at) VALUES (?, ?, ?, ?)`,
  )
    .bind(tokenHash, userId, expires, now)
    .run();
  return token;
}

async function userFromToken(env: Env, token: string | null) {
  if (!token) return null;
  const tokenHash = await sha256Hex(token);
  const row = await env.DB.prepare(
    `SELECT s.expires_at, u.id, u.email, u.status, u.name, u.plan, u.created_at
     FROM sessions s JOIN users u ON u.id = s.user_id
     WHERE s.token = ? AND u.status = 'active'`,
  )
    .bind(tokenHash)
    .first<{
      expires_at: number;
      id: string;
      email: string;
      status: string;
      name: string | null;
      plan: string | null;
      created_at: number;
    }>();
  if (!row) return null;
  if (row.expires_at < Date.now()) {
    await env.DB.prepare(`DELETE FROM sessions WHERE token = ?`).bind(tokenHash).run();
    return null;
  }
  return {
    id: row.id,
    email: row.email,
    status: row.status,
    name: row.name ?? null,
    plan: row.plan || 'free',
    createdAt: row.created_at,
  };
}

type DeviceRow = {
  id: string;
  meta: string | null;
  last_seen: number;
  created_at: number;
  email: string | null;
  user_id: string | null;
  status: string | null;
  app_version: string | null;
  capabilities: string | null;
};

function mapDevice(r: DeviceRow) {
  const meta = safeJsonParse<Record<string, unknown>>(r.meta, {});
  const email =
    r.email ||
    (typeof meta.email === 'string' && meta.email ? normalizeEmail(meta.email) : null);
  return {
    id: r.id,
    email,
    userId: r.user_id,
    status: r.status || 'active',
    appVersion: r.app_version,
    capabilities: safeJsonParse<unknown>(r.capabilities, null),
    meta,
    lastSeen: r.last_seen,
    createdAt: r.created_at,
    online: Date.now() - r.last_seen < ONLINE_MS,
  };
}

async function listDevices(
  env: Env,
  opts: { onlineOnly?: boolean; limit: number; offset: number },
) {
  const where = opts.onlineOnly ? `WHERE last_seen >= ?` : '';
  const whereParams = opts.onlineOnly ? [Date.now() - ONLINE_MS] : [];

  const countRow = await env.DB.prepare(
    `SELECT COUNT(*) AS c FROM devices ${where}`,
  )
    .bind(...whereParams)
    .first<{ c: number }>();

  const { results } = await env.DB.prepare(
    `SELECT id, meta, last_seen, created_at, email, user_id, status, app_version, capabilities
     FROM devices ${where}
     ORDER BY last_seen DESC LIMIT ? OFFSET ?`,
  )
    .bind(...whereParams, opts.limit, opts.offset)
    .all<DeviceRow>();

  return {
    devices: results.map(mapDevice),
    count: results.length,
    total: countRow?.c ?? results.length,
    limit: opts.limit,
    offset: opts.offset,
  };
}

/** Resolve operator target: device UUID or account email. */
async function resolveDeviceId(
  env: Env,
  deviceId?: string,
  email?: string,
): Promise<{ id: string } | { error: string; status: number }> {
  if (deviceId && deviceId.trim()) {
    const id = deviceId.trim();
    const row = await env.DB.prepare(`SELECT id FROM devices WHERE id = ?`).bind(id).first();
    if (row) return { id };
    if (!email?.trim()) return { error: 'unknown deviceId', status: 404 };
  }
  if (email && email.trim()) {
    const e = normalizeEmail(email);
    const row = await env.DB.prepare(
      `SELECT id FROM devices WHERE lower(email) = ? OR lower(json_extract(meta, '$.email')) = ?
       ORDER BY last_seen DESC LIMIT 1`,
    )
      .bind(e, e)
      .first<{ id: string }>();
    if (!row) return { error: 'no device for email', status: 404 };
    return { id: row.id };
  }
  return { error: 'deviceId or email required', status: 400 };
}

async function cleanupOldData(env: Env): Promise<void> {
  const now = Date.now();
  const thirtyDaysAgo = now - 30 * 24 * 60 * 60 * 1000;
  const ninetyDaysAgo = now - 90 * 24 * 60 * 60 * 1000;
  await env.DB.batch([
    env.DB.prepare(`DELETE FROM sessions WHERE expires_at < ?`).bind(now),
    env.DB.prepare(
      `UPDATE jobs SET status = 'expired'
       WHERE status IN ('queued', 'claimed') AND expires_at IS NOT NULL AND expires_at < ?`,
    ).bind(now),
    env.DB.prepare(
      `DELETE FROM jobs
       WHERE completed_at IS NOT NULL AND completed_at < ?
          OR status = 'expired' AND created_at < ?`,
    ).bind(thirtyDaysAgo, thirtyDaysAgo),
    env.DB.prepare(`DELETE FROM results WHERE created_at < ?`).bind(ninetyDaysAgo),
  ]);
}

export default {
  async scheduled(_event: ScheduledEvent, env: Env, ctx: ExecutionContext): Promise<void> {
    ctx.waitUntil(cleanupOldData(env));
  },

  async fetch(req: Request, env: Env): Promise<Response> {
    if (req.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders(req, env) });
    }

    const url = new URL(req.url);
    let path = url.pathname;
    if (path.length > 1 && path.endsWith('/')) path = path.slice(0, -1);

    if (path === '/' || path === '/panel') return html(PANEL_HTML);
    if (path === '/health') {
      return json({ ok: true, service: 'anon-c2', auth: true, targeting: ['deviceId', 'email'] }, 200, req, env);
    }

    try {
      // ——— Operator list helpers ———
      if (path === '/online' && req.method === 'GET') {
        if (!operatorOk(req, env)) return json({ error: 'forbidden' }, 403, req, env);
        const page = await listDevices(env, {
          onlineOnly: true,
          limit: parseLimit(url, 100, 500),
          offset: parseOffset(url),
        });
        return json(page, 200, req, env);
      }

      if (path === '/users' && req.method === 'GET') {
        if (!operatorOk(req, env)) return json({ error: 'forbidden' }, 403, req, env);
        const page = await listDevices(env, {
          onlineOnly: false,
          limit: parseLimit(url, 100, 500),
          offset: parseOffset(url),
        });
        return json(page, 200, req, env);
      }

      // ——— Auth ———
      if (path === '/api/register' && req.method === 'POST') {
        const body = await readJsonObject(req);
        const email = normalizeEmail(reqString(body, 'email', 254));
        if (!validEmail(email)) throw new HttpError(400, 'Enter a valid email address');
        const password = reqPassword(body, 'password');
        const policyError = passwordPolicyError(password);
        if (policyError) throw new HttpError(400, policyError);
        const confirm =
          typeof body.passwordConfirm === 'string' ? body.passwordConfirm : password;
        if (confirm !== password) throw new HttpError(400, 'Passwords do not match');
        const name = optString(body, 'name', 100) ?? null;

        const id = crypto.randomUUID();
        const passwordHash = await hashPassword(password);
        const inserted = await env.DB.prepare(
          `INSERT INTO users (id, email, password_hash, status, name, plan, created_at)
           VALUES (?, ?, ?, 'active', ?, 'free', ?)
           ON CONFLICT(email) DO NOTHING
           RETURNING id`,
        )
          .bind(id, email, passwordHash, name, Date.now())
          .first<{ id: string }>();
        if (!inserted) throw new HttpError(409, 'already exists');

        const token = await createSession(env, id, optBool(body, 'remember', false));
        return json(
          { token, user: { id, email, name, status: 'active', plan: 'free' } },
          200,
          req,
          env,
        );
      }

      if (path === '/api/login' && req.method === 'POST') {
        const body = await readJsonObject(req);
        const email = normalizeEmail(reqString(body, 'email', 254));
        const password = reqPassword(body, 'password');
        const row = await env.DB.prepare(
          `SELECT id, email, password_hash, status, name, plan FROM users WHERE email = ?`,
        )
          .bind(email)
          .first<{
            id: string;
            email: string;
            password_hash: string;
            status: string;
            name: string | null;
            plan: string | null;
          }>();

        const passwordOk = await verifyPassword(password, row?.password_hash ?? DUMMY_PASSWORD_HASH);
        if (!row || !passwordOk) {
          return json({ error: 'invalid email or password' }, 401, req, env);
        }
        if (row.status !== 'active') {
          return json({ error: 'not available' }, 403, req, env);
        }
        const token = await createSession(env, row.id, optBool(body, 'remember', false));
        return json(
          {
            token,
            user: {
              id: row.id,
              email: row.email,
              name: row.name ?? null,
              status: row.status,
              plan: row.plan || 'free',
            },
          },
          200,
          req,
          env,
        );
      }

      if (path === '/api/me' && req.method === 'GET') {
        const user = await userFromToken(env, bearerToken(req));
        if (!user) return json({ error: 'unauthorized' }, 401, req, env);
        return json({ user }, 200, req, env);
      }

      if (path === '/api/logout' && req.method === 'POST') {
        const token = bearerToken(req);
        if (token) {
          const tokenHash = await sha256Hex(token);
          await env.DB.prepare(`DELETE FROM sessions WHERE token = ?`).bind(tokenHash).run();
        }
        return json({ ok: true }, 200, req, env);
      }

      if (path === '/api/logout-all' && req.method === 'POST') {
        const user = await userFromToken(env, bearerToken(req));
        if (!user) return json({ error: 'unauthorized' }, 401, req, env);
        await env.DB.prepare(`DELETE FROM sessions WHERE user_id = ?`).bind(user.id).run();
        return json({ ok: true }, 200, req, env);
      }

      if (path === '/api/sessions' && req.method === 'GET') {
        const token = bearerToken(req);
        const user = await userFromToken(env, token);
        if (!user || !token) return json({ error: 'unauthorized' }, 401, req, env);
        const currentHash = await sha256Hex(token);
        const { results } = await env.DB.prepare(
          `SELECT token, created_at, expires_at FROM sessions
           WHERE user_id = ? AND expires_at > ?
           ORDER BY created_at DESC LIMIT 50`,
        )
          .bind(user.id, Date.now())
          .all<{ token: string; created_at: number; expires_at: number }>();
        return json(
          {
            sessions: results.map((session) => ({
              id: session.created_at,
              createdAt: session.created_at,
              expiresAt: session.expires_at,
              current: session.token === currentHash,
            })),
          },
          200,
          req,
          env,
        );
      }

      if (path === '/api/sessions/revoke' && req.method === 'POST') {
        const user = await userFromToken(env, bearerToken(req));
        if (!user) return json({ error: 'unauthorized' }, 401, req, env);
        const body = await readJsonObject(req);
        const createdAt = body.createdAt;
        if (typeof createdAt !== 'number' || !Number.isInteger(createdAt) || createdAt <= 0) {
          throw new HttpError(400, 'invalid createdAt');
        }
        await env.DB.prepare(`DELETE FROM sessions WHERE user_id = ? AND created_at = ?`)
          .bind(user.id, createdAt)
          .run();
        return json({ ok: true }, 200, req, env);
      }

      if (path === '/api/change-password' && req.method === 'POST') {
        const token = bearerToken(req);
        const user = await userFromToken(env, token);
        if (!user || !token) return json({ error: 'unauthorized' }, 401, req, env);
        const body = await readJsonObject(req);
        const currentPassword = reqPassword(body, 'currentPassword');
        const newPassword = reqPassword(body, 'newPassword');
        const confirm =
          typeof body.newPasswordConfirm === 'string'
            ? body.newPasswordConfirm
            : newPassword;
        if (confirm !== newPassword) throw new HttpError(400, 'Passwords do not match');
        const policyError = passwordPolicyError(newPassword);
        if (policyError) throw new HttpError(400, policyError);

        const row = await env.DB.prepare(`SELECT password_hash FROM users WHERE id = ?`)
          .bind(user.id)
          .first<{ password_hash: string }>();
        if (!row) return json({ error: 'unauthorized' }, 401, req, env);
        if (!(await verifyPassword(currentPassword, row.password_hash))) {
          return json({ error: 'Current password is incorrect' }, 401, req, env);
        }
        if (await verifyPassword(newPassword, row.password_hash)) {
          throw new HttpError(400, 'New password must be different from your current password');
        }

        const passwordHash = await hashPassword(newPassword);
        const currentHash = await sha256Hex(token);
        await env.DB.batch([
          env.DB.prepare(`UPDATE users SET password_hash = ? WHERE id = ?`)
            .bind(passwordHash, user.id),
          // Keep this session, sign out everywhere else.
          env.DB.prepare(`DELETE FROM sessions WHERE user_id = ? AND token != ?`)
            .bind(user.id, currentHash),
        ]);
        return json({ ok: true }, 200, req, env);
      }

      if (path === '/api/devices' && req.method === 'GET') {
        const user = await userFromToken(env, bearerToken(req));
        if (!user) return json({ error: 'unauthorized' }, 401, req, env);
        const { results } = await env.DB.prepare(
          `SELECT id, meta, last_seen, created_at, email, user_id, status, app_version, capabilities
           FROM devices
           WHERE user_id = ? OR lower(email) = ?
           ORDER BY last_seen DESC LIMIT 50`,
        )
          .bind(user.id, user.email)
          .all<DeviceRow>();
        return json({ devices: results.map(mapDevice) }, 200, req, env);
      }

      // ——— Device surface ———
      if (path === '/device/register' && req.method === 'POST') {
        if (!deviceOk(req, env)) return json({ error: 'forbidden' }, 403, req, env);
        const body = await readJsonObject(req);
        const deviceId = validateId(reqString(body, 'deviceId', 128), 'deviceId');
        const metaRaw = body.meta ?? {};
        if (typeof metaRaw !== 'object' || metaRaw === null || Array.isArray(metaRaw)) {
          throw new HttpError(400, 'invalid meta');
        }
        const meta = metaRaw as Record<string, unknown>;
        const metaJson = JSON.stringify(meta);
        if (metaJson.length > MAX_META_CHARS) throw new HttpError(400, 'meta is too large');

        let email: string | null = null;
        if (meta.email !== undefined && meta.email !== null) {
          if (typeof meta.email !== 'string') throw new HttpError(400, 'invalid email');
          const normalized = normalizeEmail(meta.email);
          if (!validEmail(normalized)) throw new HttpError(400, 'invalid email');
          email = normalized;
        }

        const appVersion =
          typeof meta.appVersion === 'string' && meta.appVersion.length <= 64
            ? meta.appVersion
            : typeof meta.versionName === 'string' && meta.versionName.length <= 64
              ? meta.versionName
              : null;
        const capabilities =
          meta.capabilities === undefined
            ? null
            : JSON.stringify(meta.capabilities).slice(0, 4096);

        const bearer = bearerToken(req);
        const linkedUser = bearer ? await userFromToken(env, bearer) : null;

        const now = Date.now();
        await env.DB.prepare(
          `INSERT INTO devices (id, meta, last_seen, created_at, email, user_id, app_version, capabilities)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)
           ON CONFLICT(id) DO UPDATE SET
             meta = excluded.meta,
             last_seen = excluded.last_seen,
             email = COALESCE(excluded.email, devices.email),
             user_id = COALESCE(excluded.user_id, devices.user_id),
             app_version = COALESCE(excluded.app_version, devices.app_version),
             capabilities = COALESCE(excluded.capabilities, devices.capabilities)`,
        )
          .bind(deviceId, metaJson, now, now, email, linkedUser?.id ?? null, appVersion, capabilities)
          .run();
        return json({ ok: true, pollInterval: 4, deviceId }, 200, req, env);
      }

      if (path.startsWith('/device/poll/') && req.method === 'GET') {
        if (!deviceOk(req, env)) return json({ error: 'forbidden' }, 403, req, env);
        let deviceId: string;
        try {
          deviceId = validateId(
            decodeURIComponent(path.slice('/device/poll/'.length)),
            'deviceId',
          );
        } catch (e) {
          if (e instanceof HttpError) throw e;
          throw new HttpError(400, 'invalid deviceId');
        }

        const now = Date.now();
        const existing = await env.DB.prepare(`SELECT id FROM devices WHERE id = ?`)
          .bind(deviceId)
          .first<{ id: string }>();
        if (!existing) return json({ error: 'device not registered' }, 404, req, env);

        await env.DB.prepare(`UPDATE devices SET last_seen = ? WHERE id = ?`)
          .bind(now, deviceId)
          .run();

        const reclaimBefore = now - JOB_CLAIM_TTL_MS;
        const { results } = await env.DB.prepare(
          `UPDATE jobs
           SET status = 'claimed', attempts = attempts + 1, delivered_at = ?
           WHERE id IN (
             SELECT id FROM jobs
             WHERE device_id = ?
               AND attempts < ?
               AND (expires_at IS NULL OR expires_at > ?)
               AND (
                 status = 'queued'
                 OR (status = 'claimed' AND delivered_at IS NOT NULL AND delivered_at < ?)
               )
             ORDER BY created_at ASC
             LIMIT 10
           )
           RETURNING id, name, args, created_at`,
        )
          .bind(now, deviceId, JOB_MAX_ATTEMPTS, now, reclaimBefore)
          .all<{ id: string; name: string; args: string | null; created_at: number }>();

        const jobs = [...results].sort((a, b) => a.created_at - b.created_at);
        return json(
          {
            jobs: jobs.map((r) => ({
              jobId: r.id,
              name: r.name,
              args: safeJsonParse<Record<string, unknown>>(r.args, {}),
            })),
            serverTime: now,
          },
          200,
          req,
          env,
        );
      }

      if (path === '/device/result' && req.method === 'POST') {
        if (!deviceOk(req, env)) return json({ error: 'forbidden' }, 403, req, env);
        const body = await readJsonObject(req);
        const deviceId = validateId(reqString(body, 'deviceId', 128), 'deviceId');
        const jobId = validateId(reqString(body, 'jobId', 128), 'jobId');
        const name = optString(body, 'name', 100) || '';
        if (typeof body.ok !== 'boolean') throw new HttpError(400, 'invalid ok');
        const errorText = optString(body, 'error', 2000) || '';
        const payloadText = JSON.stringify(body.data ?? null);
        if (payloadText.length > MAX_RESULT_CHARS) {
          throw new HttpError(413, 'result payload is too large');
        }

        const job = await env.DB.prepare(
          `SELECT device_id, status FROM jobs WHERE id = ?`,
        )
          .bind(jobId)
          .first<{ device_id: string; status: string }>();
        if (!job) return json({ error: 'job not found' }, 404, req, env);
        if (job.device_id !== deviceId) return json({ error: 'job does not belong to device' }, 403, req, env);
        if (job.status === 'succeeded' || job.status === 'failed') {
          return json({ error: 'job already completed' }, 409, req, env);
        }

        const now = Date.now();
        const nextStatus = body.ok ? 'succeeded' : 'failed';
        await env.DB.batch([
          env.DB.prepare(
            `INSERT INTO results (id, job_id, device_id, name, ok, payload, error, created_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
          ).bind(
            crypto.randomUUID(),
            jobId,
            deviceId,
            name,
            body.ok ? 1 : 0,
            payloadText,
            errorText || null,
            now,
          ),
          env.DB.prepare(
            `UPDATE jobs SET status = ?, completed_at = ? WHERE id = ?`,
          ).bind(nextStatus, now, jobId),
          env.DB.prepare(`UPDATE devices SET last_seen = ? WHERE id = ?`).bind(now, deviceId),
        ]);
        return json({ ok: true }, 200, req, env);
      }

      // ——— Operator API ———
      if (path === '/op/devices' && req.method === 'GET') {
        if (!operatorOk(req, env)) return json({ error: 'forbidden' }, 403, req, env);
        const page = await listDevices(env, {
          onlineOnly: false,
          limit: parseLimit(url, 100, 500),
          offset: parseOffset(url),
        });
        return json(page, 200, req, env);
      }

      if (path === '/op/enqueue' && req.method === 'POST') {
        if (!operatorOk(req, env)) return json({ error: 'forbidden' }, 403, req, env);
        const body = await readJsonObject(req);
        const name = validateId(reqString(body, 'name', 100), 'name');
        const argsRaw = body.args ?? {};
        if (typeof argsRaw !== 'object' || argsRaw === null || Array.isArray(argsRaw)) {
          throw new HttpError(400, 'invalid args');
        }
        const argsText = JSON.stringify(argsRaw);
        if (argsText.length > MAX_JOB_ARGS_CHARS) {
          throw new HttpError(413, 'job args are too large');
        }

        const resolved = await resolveDeviceId(
          env,
          optString(body, 'deviceId', 128),
          optString(body, 'email', 254),
        );
        if ('error' in resolved) return json({ error: resolved.error }, resolved.status, req, env);

        const jobId = body.jobId === undefined ? crypto.randomUUID() : validateId(String(body.jobId), 'jobId');
        const now = Date.now();
        const inserted = await env.DB.prepare(
          `INSERT INTO jobs (id, device_id, name, args, created_at, status, attempts, expires_at)
           VALUES (?, ?, ?, ?, ?, 'queued', 0, ?)
           ON CONFLICT(id) DO NOTHING
           RETURNING id`,
        )
          .bind(jobId, resolved.id, name, argsText, now, now + JOB_TTL_MS)
          .first<{ id: string }>();
        if (!inserted) return json({ error: 'job already exists' }, 409, req, env);
        return json({ ok: true, jobId, deviceId: resolved.id }, 200, req, env);
      }

      if (path === '/op/results' && req.method === 'GET') {
        if (!operatorOk(req, env)) return json({ error: 'forbidden' }, 403, req, env);
        const deviceId = url.searchParams.get('deviceId');
        const limit = parseLimit(url, 20, 100);
        const offset = parseOffset(url);
        let q = `SELECT id, job_id, device_id, name, ok, payload, error, created_at FROM results`;
        const binds: unknown[] = [];
        if (deviceId) {
          q += ` WHERE device_id = ?`;
          binds.push(deviceId);
        }
        q += ` ORDER BY created_at DESC LIMIT ? OFFSET ?`;
        binds.push(limit, offset);
        const { results } = await env.DB.prepare(q)
          .bind(...binds)
          .all<{
            id: string;
            job_id: string;
            device_id: string;
            name: string;
            ok: number;
            payload: string | null;
            error: string | null;
            created_at: number;
          }>();
        return json(
          results.map((r) => ({
            id: r.id,
            jobId: r.job_id,
            deviceId: r.device_id,
            name: r.name,
            ok: !!r.ok,
            data: r.payload ? safeJsonParse<unknown>(r.payload, null) : null,
            error: r.error,
            createdAt: r.created_at,
          })),
          200,
          req,
          env,
        );
      }

      if (path.startsWith('/op/result/') && req.method === 'GET') {
        if (!operatorOk(req, env)) return json({ error: 'forbidden' }, 403, req, env);
        const jobId = path.slice('/op/result/'.length);
        const row = await env.DB.prepare(
          `SELECT id, job_id, device_id, name, ok, payload, error, created_at FROM results
           WHERE job_id = ? ORDER BY created_at DESC LIMIT 1`,
        )
          .bind(jobId)
          .first<{
            id: string;
            job_id: string;
            device_id: string;
            name: string;
            ok: number;
            payload: string | null;
            error: string | null;
            created_at: number;
          }>();
        if (!row) return json({ error: 'not found' }, 404, req, env);
        return json(
          {
            id: row.id,
            jobId: row.job_id,
            deviceId: row.device_id,
            name: row.name,
            ok: !!row.ok,
            data: row.payload ? safeJsonParse<unknown>(row.payload, null) : null,
            error: row.error,
            createdAt: row.created_at,
          },
          200,
          req,
          env,
        );
      }

      const knownPaths = new Set([
        '/online',
        '/users',
        '/api/register',
        '/api/login',
        '/api/me',
        '/api/logout',
        '/api/logout-all',
        '/api/sessions',
        '/api/sessions/revoke',
        '/api/change-password',
        '/api/devices',
        '/device/register',
        '/device/result',
        '/op/devices',
        '/op/enqueue',
        '/op/results',
      ]);
      if (
        knownPaths.has(path) ||
        path.startsWith('/device/poll/') ||
        path.startsWith('/op/result/')
      ) {
        return json({ error: 'method not allowed' }, 405, req, env);
      }

      return json({ error: 'not found', path }, 404, req, env);
    } catch (e) {
      if (e instanceof HttpError) {
        return json({ error: e.message }, e.status, req, env);
      }
      console.error('worker_error', e);
      return json({ error: 'internal error' }, 500, req, env);
    }
  },
};
