import { createHmac, randomUUID } from 'node:crypto';

const base64url = (value: unknown) => Buffer.from(JSON.stringify(value)).toString('base64url');

/** Firma un JWT HS256 como lo hace el backend; sirve para fabricar sesiones antiguas o con otro emisor. */
export function signJwt(claims: Record<string, unknown>, secret: string): string {
  const header = base64url({ alg: 'HS256', typ: 'JWT' });
  const payload = base64url(claims);
  const signature = createHmac('sha256', secret).update(`${header}.${payload}`).digest('base64url');
  return `${header}.${payload}.${signature}`;
}

/** Token de aplicación válido durante `expiresInSeconds`; sin `issuer` reproduce los de antes del iss. */
export function appToken(
  secret: string,
  opts: { sub: string; role: 'ADMIN' | 'VIEWER'; issuer?: string; expiresInSeconds?: number },
): string {
  const now = Math.floor(Date.now() / 1000);
  return signJwt(
    {
      ...(opts.issuer ? { iss: opts.issuer, jti: randomUUID() } : {}),
      sub: opts.sub,
      role: opts.role,
      iat: now,
      exp: now + (opts.expiresInSeconds ?? 3600),
    },
    secret,
  );
}
