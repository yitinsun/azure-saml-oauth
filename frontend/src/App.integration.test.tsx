import { describe, expect, it } from 'vitest';

const env = (globalThis as { process?: { env?: Record<string, string | undefined> } }).process?.env;
const base = env?.AUTH_API_BASE;

describe.skipIf(!base)('local backend integration', () => {
  it('lists two protocol objects', async () => {
    const response = await fetch(`${base}/api/public/protocols`);
    expect(response.status).toBe(200);
    const body = await response.json() as unknown[];
    expect(body).toHaveLength(2);
  });

  it('returns 401 for /api/auth/me without a session', async () => {
    const response = await fetch(`${base}/api/auth/me`);
    expect(response.status).toBe(401);
  });

  it('returns 401 for /api/registrations without a Bearer token', async () => {
    const response = await fetch(`${base}/api/registrations`);
    expect(response.status).toBe(401);
  });
});
