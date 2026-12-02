import { APIRequestContext, expect } from '@playwright/test';

/** Backend y credenciales de los tests e2e; se pueden cambiar con variables de entorno. */
export const API = process.env.API_URL ?? 'http://localhost:8080/api/v1';
export const HEALTH = API.replace(/\/api\/v1$/, '/actuator/health');

export const VIEWER = {
  user: process.env.E2E_VIEWER_USER ?? 'viewer',
  pass: process.env.E2E_VIEWER_PASSWORD ?? 'viewer',
};
export const ADMIN = {
  user: process.env.E2E_ADMIN_USER ?? 'admin',
  pass: process.env.E2E_ADMIN_PASSWORD ?? 'admin',
};

/** Secreto y emisor de los JWT de desarrollo (los valores por defecto de application.yml). */
export const JWT_SECRET = process.env.E2E_JWT_SECRET ?? 'dev-secret-dev-secret-dev-secret-32b';
export const JWT_ISSUER = process.env.E2E_JWT_ISSUER ?? 'ppa-settlement';

export type Credentials = { user: string; pass: string };

export async function backendIsUp(request: APIRequestContext): Promise<boolean> {
  return request
    .get(HEALTH)
    .then((r) => r.ok())
    .catch(() => false);
}

export async function tokenFor(request: APIRequestContext, who: Credentials): Promise<string> {
  const res = await request.post(`${API}/auth/login`, {
    data: { username: who.user, password: who.pass },
  });
  expect(res.ok(), `login de ${who.user}`).toBe(true);
  return ((await res.json()) as { token: string }).token;
}
