# ADR 0006 — Stream SSE autenticado por cabecera Authorization

**Fecha:** 2026-12-01  
**Estado:** Aceptado (sustituye la aceptación temporal del hallazgo C-1 de T9)

## Contexto

`EventSource` no permite enviar cabeceras, así que en T9 se aceptó de forma temporal que `/api/v1/notifications/stream` leyera el JWT del parámetro `?access_token=`. Dejaba el token en los logs de acceso, en el historial del navegador y en el `Referer` (hallazgo C-1 del security-auditor).

## Decisión

- El frontend consume el stream con `fetch` y `ReadableStream`, enviando `Authorization: Bearer <jwt>` como en el resto de la API. El parser de `text/event-stream` es propio (unas decenas de líneas, sin dependencias).
- El backend elimina el `BearerTokenResolver` especial: todas las rutas aceptan el token solo en la cabecera. Un token válido en la URL se ignora y la petición responde 401 (`SecurityRulesTest`).
- Como `fetch` no reconecta por sí solo, el cliente reintenta con backoff exponencial (1 s a 30 s, con jitter) y deja de hacerlo si el servidor responde 401 o 403.
- Al caducar el token el cliente cierra el stream y vuelve al login.
- Al suscribirse, el servidor envía un comentario `: connected`. Spring no envía las cabeceras de un `SseEmitter` hasta la primera escritura: sin él, el cliente no sabría que está conectado hasta el primer latido (hasta 20 s).
- Después, el servidor envía un comentario `: ping` cada ~20 s (`app.sse.heartbeat-interval`) para que los proxies (Render) no corten la conexión por inactividad. Corre en su propio planificador con varios hilos (`app.sse.heartbeat-pool-size`), aparte del de las demás tareas programadas.
- Al empezar el apagado (`ContextClosedEvent`) el servidor completa todos los streams abiertos y completa al instante los que lleguen después. El apagado ordenado de Spring espera a que terminen las peticiones en curso (hasta 30 s) y un stream SSE no termina solo; un `@PreDestroy` llegaría después de esa espera. Los clientes ven el cierre y reconectan solos.
- El cliente da la conexión por muerta si pasan 65 s sin recibir nada (`SILENCE_TIMEOUT_MS`) y reconecta. **Ese silencio debe ser mayor que 3× el intervalo del latido**: con un latido de más de ~21 s el cliente reconectaría sin parar. Hay un comentario en `application.yml` junto al intervalo.

## Alternativas descartadas

- **Cookie HttpOnly:** el frontend (Vercel) y el backend (Render) son orígenes distintos; exigiría `SameSite=None` y protección CSRF, más superficie que la cabecera.
- **Ticket de un solo uso en la URL:** el token ya no sería el JWT, pero seguiría habiendo un secreto en la URL y haría falta un endpoint y almacenamiento nuevos.
- **`@microsoft/fetch-event-source`:** resuelve lo mismo, pero añade una dependencia para unas decenas de líneas.

## Consecuencias

- El JWT deja de aparecer en URLs, logs y `Referer`.
- Se pierde la reconexión nativa de `EventSource`: la implementa el cliente y tiene sus propios tests.
- El servidor no guarda eventos ni usa `id:`: lo que ocurra mientras el stream está caído no se reenvía. Al volver a abrirse tras una caída el cliente avisa (`reconnected$`) y las pantallas con datos en vivo (alertas y liquidaciones) recargan su página actual.
- Sigue en pie la ventana de ADR 0004: el servidor no revalida el token mientras el stream está abierto, así que un token caducado puede seguir recibiendo eventos hasta que el `SseEmitter` expire (5 min como máximo). El cliente lo cierra al llegar `exp`.
