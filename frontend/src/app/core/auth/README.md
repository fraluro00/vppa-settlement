# core/auth

Pendiente (días 8–10):
- `auth.service.ts`: login contra `POST /api/v1/auth/login` y guardado del JWT.
- `auth.interceptor.ts`: añade `Authorization: Bearer <token>` a cada petición.
- `auth.guard.ts`: protege las rutas privadas.
