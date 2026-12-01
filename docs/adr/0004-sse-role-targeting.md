# ADR 0004 — Filtrado de SSE por rol mediante authorities por emitter

**Fecha:** 2026-11-21  
**Estado:** Aceptado

## Contexto

T14 necesita emitir un evento SSE de liquidación (`settlement`) únicamente a usuarios con rol ADMIN. El canal SSE existente (`NotificationStreamController`) solo asociaba cada `SseEmitter` con el nombre del usuario (owner), lo que permitía filtrar por destinatario pero no por rol.

## Decisión

Al suscribirse al canal SSE (`GET /api/v1/notifications/stream`), se capturan las authorities del `Authentication` JWT y se almacenan junto al emitter en un registro `Subscriber`. Un nuevo método `broadcastToRole(eventName, payload, role)` filtra los suscriptores activos por authority.

## Consecuencias

- El filtro por rol funciona con cualquier mecanismo de autenticación que popule authorities en el contexto de seguridad (JWT, sesión, etc.).
- No hay acoplamiento entre el módulo `settlement` (que produce el evento SSE) y la lista de usuarios administradores.
- Si el modelo de roles crece, basta añadir nuevas llamadas a `broadcastToRole` sin tocar la infraestructura del canal.
- Las authorities se fijan en el momento de la suscripción: si un usuario cambia de rol, debe reconectar el SSE.
- Si el token JWT caduca o se revoca, el suscriptor sigue recibiendo eventos ADMIN hasta que el `SseEmitter` expire (máximo 5 min). Esta ventana de exposición es conocida y aceptada en el contexto de red interna.
- La autenticación del stream pasó de `?access_token=` a la cabecera `Authorization`: ver [ADR 0006](0006-sse-autenticado-por-cabecera.md).
