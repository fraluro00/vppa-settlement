# PPA Settlement · Prueba técnica Axpo

Monitor del precio de la luz con alertas y liquidador de contratos PPA. Spring Boot + Kafka + Angular.

## Desarrollo local — credenciales

| Usuario | Contraseña | Rol    |
|---------|------------|--------|
| admin   | admin      | ADMIN  |
| viewer  | viewer     | VIEWER |

Los hashes BCrypt de desarrollo están en `application.yml` como defaults. Para cambiarlos o para generar los hashes de producción:
```bash
htpasswd -bnBC 10 "" 'tu_password' | tr -d ':\n'
```
En producción, configura `ADMIN_PASSWORD_HASH` y `VIEWER_PASSWORD_HASH` como variables de entorno (ver `.env.example`). En el perfil `demo` (Render), la app no arranca si faltan.

**Límite de intentos:** tras 5 logins fallidos en un minuto desde la misma IP (o 10 contra el mismo usuario) el login responde `429` con `Retry-After` durante el resto de la ventana, aunque se acierte la contraseña; un login correcto reinicia el contador. Si te bloqueas en local, espera ese tiempo o reinicia el backend (el estado está en memoria). Ver el ADR 0007.

## Arranque en local
```bash
docker compose up -d                          # PostgreSQL, Kafka y Kafka UI (http://localhost:8090)
cd backend && mvn -N wrapper:wrapper          # solo la primera vez: genera ./mvnw
./mvnw spring-boot:run                        # API en http://localhost:8080 · Swagger en /swagger-ui.html
cd ../frontend && npm install && npm start    # http://localhost:4200
```

## Tests
```bash
cd backend && ./mvnw test
cd frontend && npm test
cd e2e && npm install && npx playwright install chromium && npx playwright test
```
El test de avisos en vivo (`alerts-live`) necesita el stack local y el stub de REE: ver [Stub de REE](#stub-de-ree-e2e-y-plan-b-de-la-demo).

## Estructura
- `backend/` · Spring Boot, módulos `contracts`, `prices`, `settlement`, `notifications`.
- `frontend/` · Angular, una carpeta por funcionalidad en `src/app/features/`.
- `e2e/` · Playwright con page objects.
- `docs/adr/` · decisiones de arquitectura.
- `.claude/` · reglas, comandos, skill, agentes y hook para Claude Code (ver `CLAUDE.md`).

## Stub de REE (e2e y plan B de la demo)
`e2e/fixtures/ree-stub.mjs` imita la API de precios de REE (`apidatos.ree.es`) sin dependencias: sirve 24 precios sintéticos por día (valle de 85,77 €/MWh y pico de 282,34 €/MWh a las 18:00), para cualquier fecha. Sirve para el test e2e de avisos en vivo y como plan B de la demo si REE falla.

### Arrancar el stack con el stub
```bash
docker compose up -d
node e2e/fixtures/ree-stub.mjs                       # http://localhost:9099 (REE_STUB_PORT para cambiar el puerto)
cd backend && APP_REE_BASE_URL=http://localhost:9099 ./mvnw spring-boot:run
cd frontend && npm start
```
Con el backend así, la ingesta (`POST /api/v1/prices/ingest?date=YYYY-MM-DD`, solo ADMIN, o el job diario) lee del stub en lugar de REE. Los precios son sintéticos: indícalo si lo usas en la demo.

### Test e2e de avisos en vivo
```bash
cd e2e && npx playwright test alerts-live
```
Inicia sesión como `admin`, crea una alerta con umbral 250,07 €/MWh, ingiere la fecha fija `2025-01-15` y espera el toast «… pico 282,34 €/MWh» y la fila nueva en el historial, todo por el stream SSE con la cabecera `Authorization`. Al terminar borra la alerta (y sus avisos). Un segundo test comprueba que, al caducar la sesión, el stream se cierra y la app vuelve al login.

- Ingerir `2025-01-15` guarda en tu base local los 24 precios sintéticos de ese día (no coincide con datos reales; el resto de días no se toca).
- Localiza sus avisos por el id de su alerta (no depende de que estén en la primera página del historial) y usa `admin` para no mezclarse con las alertas de otros usuarios.
- `alerts-live` se salta solo si no hay backend en `localhost:8080` o si se define `BASE_URL` (despliegue); el smoke test (`smoke.spec.ts`) comprueba el login y la pantalla de precios y también se salta sin backend. Si el backend no usa el stub, `alerts-live` falla con un mensaje que lo indica.
- Variables: `API_URL`, `E2E_ADMIN_USER`/`E2E_ADMIN_PASSWORD`, `E2E_VIEWER_USER`/`E2E_VIEWER_PASSWORD`.
- `stream-tabs.spec.ts` abre 4 pestañas del mismo usuario: la primera queda como «Abierto en otra pestaña» sin reconectar en bucle, y «Reconectar aquí» la recupera sustituyendo a otra. Necesita el backend local.
- `legacy-session.spec.ts` comprueba que una sesión abierta con un token sin emisor (`iss`), como las de antes de exigirlo, se cierra, avisa y permite entrar de nuevo. Fabrica los tokens firmándolos con el secreto de desarrollo; si tu backend usa otro, define `E2E_JWT_SECRET` y `E2E_JWT_ISSUER` (por defecto, los de `application.yml`) o el test se salta con un aviso.

### Plan B de la demo si REE falla
1. **En local:** el arranque de arriba y, con el backend ya levantado, ingerir el día a mostrar:
   `curl -X POST -H "Authorization: Bearer <token de admin>" "http://localhost:8080/api/v1/prices/ingest?date=2026-12-01"`.
2. **En Render:** define `APP_REE_BASE_URL` en el servicio con una URL pública del stub (por ejemplo, un túnel hacia tu máquina: `cloudflared tunnel --url http://localhost:9099`), reinicia y lanza la ingesta como arriba contra la URL del backend. Para volver a REE, quita la variable y reinicia.

## Limitaciones conocidas
- El selector de contratos de la pantalla de liquidaciones carga solo los 100 primeros (tope de página del backend); a partir de ahí, el resto no aparece.
- La columna «Alerta» del historial de avisos resuelve el umbral con las 100 primeras alertas propias; las demás se muestran como dirección + id corto.

## Rutina de la demo

La demo corre en servicios gratuitos que **se duermen o se apagan** si no se usan (ver `docs/adr/0002-hosting-gratuito.md`). Antes de la defensa, en este orden:

### 1. Aiven: PostgreSQL y Kafka en *Running*
Aiven apaga («power off», no borra) los servicios gratuitos que no tienen actividad continua, y avisa antes con una notificación. La documentación no publica el plazo ni dice qué pasa con los datos tras el apagado.
1. En la [consola de Aiven](https://console.aiven.io), abre cada servicio (PostgreSQL y Kafka). Si está apagado, enciéndelo desde la propia consola.
2. Espera a que ambos pasen a *Running*.
3. Si Kafka estaba apagado, comprueba en su pestaña *Topics* que siguen los 4 (`market.prices.ingested`, `contracts.events`, `settlement.calculated`, `events.dlt`).

### 2. Render: despertar el backend (hasta 8 min)
Render duerme el servicio tras 15 minutos sin tráfico. Despertarlo arranca la JVM de cero con 0,1 CPU: en local, con los mismos límites, se han medido **entre 5 y 7 minutos**.
```bash
scripts/wake-demo.sh https://<tu-servicio>.onrender.com        # espera hasta 480 s; el segundo argumento cambia el plazo
```
El script pregunta primero a `/actuator/health/liveness` (¿ha arrancado el proceso?) y luego a `/actuator/health/readiness` (¿llega a PostgreSQL y a Kafka?). Si termina en rojo con la instancia viva, casi seguro es que Aiven tiene un servicio apagado: vuelve al paso 1.

### 3. Comprobar
1. `curl -s https://<tu-servicio>.onrender.com/actuator/health/readiness` → `{"status":"UP"}`. Con un token de ADMIN se ven los componentes (`db` y `kafka`):
   ```bash
   TOKEN=$(curl -s -X POST https://<tu-servicio>.onrender.com/api/v1/auth/login -H 'Content-Type: application/json' \
     -d '{"username":"admin","password":"<tu contraseña>"}' | python3 -c 'import sys,json; print(json.load(sys.stdin)["token"])')
   curl -s https://<tu-servicio>.onrender.com/actuator/health/readiness -H "Authorization: Bearer $TOKEN"
   ```
2. Abre el panel de Vercel, inicia sesión y comprueba **que los datos siguen ahí** (contratos y liquidaciones). Si Aiven se apagó, no está documentado que se conserven: los datos de demo reproducibles son la tarea T24.
3. Crea una alerta con un umbral bajo, lanza la ingesta como ADMIN (`POST /api/v1/prices/ingest?date=AAAA-MM-DD`) y comprueba que llega el aviso en vivo.

### La semana de la defensa: mantener despierta la instancia
Solo esa semana, un monitor externo (por ejemplo UptimeRobot, plan gratuito) puede hacer una petición cada 10 minutos, menos que los 15 de inactividad de Render:
- URL: `https://<tu-servicio>.onrender.com/actuator/health/readiness`, intervalo de **10 minutos** y, si el monitor lo permite, comprobando que la respuesta contiene `UP`.
- **Actívalo el lunes y desactívalo al terminar la defensa.** Render da 750 horas de instancia gratuitas al mes y una semana son 168, de sobra; dejarlo activo todo el mes consumiría casi todas.
- Además de despertar a Render, readiness consulta PostgreSQL y Kafka, así que también ejercita Aiven. La documentación de Aiven cuenta como actividad de Kafka el producir y consumir mensajes y no dice si una consulta de metadatos cuenta; la ingesta diaria (14:30, hora de Madrid) sí produce mensajes si la instancia está despierta.

## Despliegue de la demo
Ver `docs/adr/0002-hosting-gratuito.md` y la skill `/desplegar-demo` de Claude Code.

## Licencia
Código propio bajo licencia [MIT](LICENSE). Las *skills* de terceros de `.claude/skills/` mantienen sus propias licencias: ver [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## Avisos de terceros
Las *skills* de diseño de `.claude/skills/` son de terceros (MIT y Apache-2.0); sus avisos de copyright están en [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). Se reinstalan o actualizan con `npx skills add <origen>` (los orígenes y versiones están en `skills-lock.json`).

