# Auditoría de seguridad, segunda pasada (T10): hardening tras la auditoría T9

**Fecha:** 2026-12-02
**Rama:** `feat/t10-hardening-seguridad`
**Commits revisados:** `35a4018` (cabeceras), `bbacd3b` (ADR 0007), `fa0ac89` (límite de intentos de login), `907892f` (`SWAGGER_ENABLED`), `1a43341` (Dependabot y `npm audit`). Solo he podido identificar estos cinco, que son los que aparecen en el estado de git. No tenía `git log`, así que los cambios anteriores de T10 (límites en los DTO, `iss` y `jti`) los he revisado en el código actual de la rama sin poder atribuirlos a un commit.
**Método:** solo lectura del código. No he ejecutado tests, la aplicación ni el despliegue.
**Autor:** agente `security-auditor` (informe guardado sin cambios; las anotaciones de la revisión van aparte, al final).

## 1. Resumen ejecutivo

| Severidad | Nº |
|---|---|
| Crítico | 0 |
| Alto | 0 |
| Medio | 3 |
| Bajo | 9 |
| Informativo | 6 |

**Conclusión:** no queda abierto ningún hallazgo crítico ni alto, así que según el criterio de T21 **el despliegue no se bloquea**. Los tres hallazgos medios afectan al límite de intentos de login:

- **M-1:** el límite se puede saltar con peticiones en paralelo.
- **M-2:** cualquiera puede bloquear a `admin`.
- **M-3:** el límite depende de una topología de proxy en Render que todavía no se ha comprobado.

Conviene corregir M-1 y M-2 antes de la demo, o aceptarlos por escrito. M-3 tiene que comprobarse en T21 junto con HSTS.

## 2. Estado de los hallazgos de T9

Los hallazgos de T9 los he sacado de `scripts/github/crear-issues-seguridad.sh:39-80`, que es la fuente que tenía. No he leído el informe original de T9.

| Hallazgo T9 | Estado | Evidencia |
|---|---|---|
| C-1: JWT en `?access_token=` en el stream SSE | **Cerrado** | `SecurityConfig.java:78-80` usa el resolver por defecto. No hay `BearerTokenResolver` ni `setAllowUriQueryParameter` en `backend/src/main` (búsqueda sin resultados). Los tests están en `SecurityRulesTest.java:145,152`. En el frontend, `notification-stream.service.ts:128` envía la cabecera `Authorization`. |
| `@Size` en los DTO de entrada | **Cerrado** | `AuthController.java:39-41` (usuario 64 caracteres, contraseña 72 bytes con `@MaxUtf8Bytes`), `MaxUtf8BytesValidator.java:17-19`, `ContractController.java:107-123` (`counterparty` 120). `AlertController.java:117-119` no tiene campos de texto. `PageQuery.java:10-17` limita `size` a 100. Los únicos `@RequestParam String` son `period` (`SettlementController.java:49`, convertido con `YearMonth.parse`) y los `LocalDate`/`UUID`, que van tipados. |
| `Cache-Control: no-store` en 401, 403 y login | **Cerrado** | `SecurityConfig.java:84`. El test `LoginRateLimitTest.java:60` lo comprueba en el 429. |
| JWT con `iss` y `jti`, y validación de `iss` | **Cerrado** | `AuthService.java:65-66` y `SecurityConfig.java:125-129` (`JwtValidators.createDefaultWithIssuer`). |
| Cabeceras de seguridad (nosniff, Referrer-Policy, CSP) | **Cerrado** | `SecurityConfig.java:81-87` y `:95-107`. Los 401 y 403 salen en UTF-8 (`:160`). |
| Límite de intentos de login | **Parcial** | Está implementado (`LoginRateLimiter.java`, `AuthService.java:42-51`), pero se puede saltar con concurrencia (M-1), permite bloquear cuentas a propósito (M-2) y depende del proxy (M-3). |
| Revisión de dependencias | **Parcial** | `dependabot.yml:5-32` y `npm audit` en `ci.yml:38,54`. No hay ningún control que haga fallar la CI por vulnerabilidades en Maven (B-7). |
| ADR sobre Swagger público | **Cerrado** | `docs/adr/0007-…md:46-50`, `application.yml:28-31` y el test `SwaggerEnabledTest.java:68-87`. |

## 3. Hallazgos nuevos

### M-1 · Medio · El límite de login se salta con peticiones concurrentes (TOCTOU)
**Dónde:** `AuthService.java:42-51`, `LoginRateLimiter.java:51` y `:62`

**Descripción:** `checkAllowed` y `recordFailure` son métodos `synchronized`, pero por separado. Entre uno y otro se ejecuta `authManager.authenticate` (bcrypt, decenas de milisegundos) sin ningún bloqueo. Todas las peticiones que estén en curso a la vez pasan `checkAllowed` antes de que se registre el primer fallo. Ningún test cubre la concurrencia: no aparecen `Thread`, `Executor` ni `parallel` en los tests de `shared/security`.

**Explotación:** un atacante lanza ráfagas de N peticiones en paralelo (hasta los 200 hilos que Tomcat tiene por defecto) contra `admin` desde una sola IP. Las N comprueban la contraseña y, al terminar, quedan registrados N fallos. Como todos caducan a la vez, al minuto siguiente puede lanzar otra ráfaga. En la práctica pasa de 5 intentos por minuto a unos 200. Además, cada ráfaga son 200 cálculos de bcrypt en la CPU limitada de Render free, así que también sirve para dejar sin servicio la instancia sin estar autenticado.

**Corrección:** reservar el intento de forma atómica dentro del mismo bloqueo, contando el intento como fallo de antemano, y deshacer la reserva si el login sale bien.
```java
// LoginRateLimiter
public synchronized void acquire(String ip, String username) {
    checkAllowed(ip, username);      // lanza 429
    recordFailure(ip, username);     // cuenta el intento por adelantado
}
// AuthService.login: rateLimiter.acquire(...); try { authenticate } catch { throw e; }
//                   rateLimiter.recordSuccess(...)   // ya borra los contadores
```
Hay que añadir un test con `ExecutorService` que lance 20 logins incorrectos en paralelo y espere que como mucho 5 devuelvan 401.

### M-2 · Medio · Cualquiera puede bloquear la cuenta `admin`
**Dónde:** `LoginRateLimiter.java:54-58`, `AuthService.java:42`. El propio test `LoginRateLimitTest.java:102-106` demuestra el comportamiento.

**Descripción:** al llegar a 10 fallos por usuario se bloquea **a ese usuario desde cualquier IP**, también con la contraseña correcta. El nombre `admin` es público (`InMemoryUserConfig.java:21`, `README.md:9`). El ADR 0007 (`:35`) dice que «un usuario legítimo que se equivoca no debería bloquear a otros», pero el bloqueo por usuario hace precisamente eso. Lo único que reinicia el contador es un login correcto (`:69-72`), y el usuario bloqueado no puede hacerlo.

**Explotación:** basta con 10 peticiones por minuto desde 2 IP (5 cada una) con `{"username":"admin","password":"x"}`. Con eso el evaluador no puede entrar como `admin` mientras dure el ataque. Para el atacante el coste es mínimo. Como la normalización convierte `" ADMIN "` en `admin` (`:114-116`), cualquier variante del nombre cuenta igual.

**Corrección:** eximir del bloqueo por usuario a los pares (IP, usuario) que hayan entrado bien hace poco. Es el enfoque de «dispositivo conocido» de OWASP. Por ejemplo, guardar un `Map<ip|user, Instant lastSuccess>` acotado a 24 h y, en `checkAllowed`, ignorar el contador por usuario si el par aparece ahí. Si no se corrige, hay que documentarlo en el ADR 0007 como riesgo aceptado, junto con la alternativa de usar un retardo progresivo en lugar de un bloqueo total.

### M-3 · Medio (sin verificar) · La IP del cliente depende de la topología de proxies de Render
**Dónde:** `application.yml:21`, `AuthController.java:31-32`

**Descripción:** con `forward-headers-strategy: native`, Tomcat solo usa `X-Forwarded-For` si la conexión viene de una IP de sus `internal-proxies` por defecto (redes privadas y loopback). No sé qué IP de origen tiene el balanceador de Render ni si delante hay una CDN con IP públicas. No he podido comprobarlo.

**Explotación:** hay dos casos.
1. Si el salto que llega a Tomcat no es de confianza, `getRemoteAddr()` devuelve la IP del balanceador y todos los clientes comparten el mismo contador. Con 5 fallos de cualquiera se bloquea el login de todos durante un minuto (denegación de servicio global), y además no se emite HSTS.
2. Si la cadena tiene varios saltos de confianza, la IP que se usa puede no ser la del cliente.

**Corrección:** configurar los proxies de confianza de forma explícita (`server.tomcat.remoteip.internal-proxies` con el rango real de Render) y, en T21, comprobar con dos redes distintas que `getRemoteAddr()` cambia y que llega `Strict-Transport-Security`. Puede hacerse con un log de depuración temporal o un endpoint de diagnóstico solo en `demo`.

### B-1 · Bajo · El `sub` del JWT no es el usuario canónico
**Dónde:** `AuthService.java:67` (`.subject(username)` con lo que se escribió en el formulario)

**Descripción:** `InMemoryUserDetailsManager` busca el usuario sin distinguir mayúsculas (así lo implementa Spring Security; no lo he comprobado en ejecución), así que un login con `ADMIN` funciona y emite `sub=ADMIN`. El propietario de las alertas sale de `auth.getName()` (`AlertController.java:64,75,81,88`) y el stream SSE compara con `equals` (`NotificationStreamController.java:94`). El frontend también guarda el nombre tal como se escribió (`auth.service.ts:38`).

**Efecto:** las alertas y avisos de una misma persona quedan repartidas entre `admin` y `ADMIN`, y la auditoría se vuelve inconsistente. No da acceso a datos de otra cuenta.

**Corrección:** `.subject(authentication.getName())`, y devolver ese nombre en la respuesta del login para que el frontend lo use.

### B-2 · Bajo · El secreto del JWT no se valida al arrancar
**Dónde:** `SecurityConfig.java:119-122`

**Descripción:** el secreto se usa tal cual como bytes UTF-8. Si `JWT_SECRET` mide menos de 32 bytes, Nimbus lo rechaza al firmar: la aplicación arranca, pero el login da 500. Un secreto de 32 caracteres con poca entropía (por ejemplo `aaaa…`) se acepta sin aviso.

**Corrección:** fallar al arrancar si mide menos de 32 bytes. Mejor aún, aceptar el secreto en Base64 (`Base64.getDecoder().decode(secret)`) y documentar `openssl rand -base64 48`.

### B-3 · Bajo · Hay valores por defecto con secretos en `application.yml`
**Dónde:** `application.yml:7` (contraseña de la base de datos `ppa`), `:50` (`dev-secret-…-32b`, que también está en `e2e/support/api.ts:17`) y `:59-60` (hashes de `admin`/`admin` y `viewer`/`viewer`, según `README.md:9-10`).

**Descripción:** el perfil `demo` los sustituye sin valores por defecto (`application-demo.yml:17-19`, test `DemoProfileConfigTest.java:17-19`) y el Dockerfile activa `demo` (`Dockerfile:14`). Pero si en Render se define `SPRING_PROFILES_ACTIVE` con otro valor, la API arrancaría con un secreto público y cualquiera podría firmar un token de ADMIN.

**Corrección:** mover los valores de desarrollo a un perfil `local` (`application-local.yml`) y dejar el `application.yml` base sin valores por defecto. Otra opción es un `@PostConstruct` que impida arrancar con el secreto de desarrollo si no está activo un perfil `local` o `test`.

### B-4 · Bajo · El stream SSE no limita las conexiones por usuario
**Dónde:** `NotificationStreamController.java:33-49`

**Descripción:** cada `GET /notifications/stream` añade un suscriptor que dura 5 minutos (`:24`). No hay tope por usuario.

**Explotación:** un VIEWER autenticado abre miles de streams. Agota conexiones de Tomcat y memoria (con `-Xmx350m`), y cada latido recorre todos los suscriptores.

**Corrección:** limitar los suscriptores por `username` (por ejemplo, 3) y cerrar el más antiguo al superarlo.

### B-5 · Bajo · Las alertas no tienen límite por usuario
**Dónde:** `CreateAlertUseCase.java:16-24`, `EvaluateAlertsUseCase.java:37`

**Descripción:** un VIEWER puede crear alertas sin límite. Cada ingesta carga **todas** las alertas activas y genera hasta 24 avisos por alerta.

**Explotación:** un millón de alertas convierte cada ingesta en un problema de memoria y de base de datos, y llena `alert_notification`.

**Corrección:** un máximo por propietario (por ejemplo, 50) que responda 409 con `ConflictException`.

### B-6 · Bajo · El workflow de CI no declara `permissions:` y fija las acciones por etiqueta
**Dónde:** `ci.yml:1-7` (sin bloque `permissions`), `:14-15,28-29,47-48` (`@v4`)

**Descripción:** el `GITHUB_TOKEN` recibe los permisos por defecto del repositorio, que no he podido comprobar. Las etiquetas `@v4` se pueden mover.

**Corrección:**
```yaml
permissions:
  contents: read
```
Además, fijar las acciones por SHA (`actions/checkout@<sha> # v4.x`). Dependabot ya actualiza los SHA fijados (`dependabot.yml:26-32`).

### B-7 · Bajo · No hay control de vulnerabilidades de Maven en la CI
**Dónde:** `dependabot.yml:5-11` y `ci.yml:20`

**Descripción:** `dependabot.yml` solo configura actualizaciones de versión semanales. Las alertas y actualizaciones de seguridad dependen de la configuración del repositorio, que no he podido comprobar. Una dependencia de Maven con un CVE conocido no hace fallar la CI, a diferencia de lo que ocurre con npm. `springdoc` está fijado a `3.0.0` fuera de la BOM (`pom.xml:22,71-75`).

**Corrección:** activar «Dependabot alerts» y «security updates» en el repositorio y añadir `actions/dependency-review-action` en los PR, o `osv-scanner` sobre `backend/pom.xml`. No he podido consultar los CVE de Spring Boot 4.1.0 ni de springdoc 3.0.0 porque no tenía acceso a la red.

### B-8 · Bajo · El contenedor se ejecuta como root
**Dónde:** `Dockerfile:10-16`

**Descripción:** no hay ninguna directiva `USER`, y las imágenes base usan etiquetas flotantes.

**Corrección:** añadir `RUN useradd -r -u 10001 app` y `USER 10001` antes de `ENTRYPOINT`, y fijar las imágenes por digest. Dependabot puede gestionarlo con el ecosistema `docker`.

### B-9 · Bajo · No existe `.env.example`
**Dónde:** lo cita `README.md:16` y lo exige `CLAUDE.md`, pero no lo he encontrado en el repositorio.

**Efecto:** las variables que necesita el perfil `demo` (`JWT_SECRET`, `*_PASSWORD_HASH`, `CORS_ORIGINS`, `KAFKA_*`, `DB_*`, `SWAGGER_ENABLED`, `LOGIN_*`, `JWT_ISSUER`) no están documentadas, lo que aumenta el riesgo de configurar mal el despliegue (por ejemplo, B-3 o M-3).

**Corrección:** crear `.env.example` con todas las claves, sin valores reales.

### Informativos
- **I-1:** `page` no tiene límite superior (`PageQuery.java:11`). El offset se calcula como `long` (`SettlementJdbcAdapter.java:54`, y Spring Data hace lo mismo), así que no se desborda. El impacto es despreciable.
- **I-2:** `LoginRateLimiter.java:57` escribe un `WARN` con la IP por cada petición bloqueada. Durante un ataque eso infla los logs, y la IP es un dato personal (RGPD). Conviene limitar la frecuencia del log o registrarlo solo en la transición a bloqueado.
- **I-3:** `/auth/login` es público y Jackson lee el cuerpo completo antes de validar. No hay ningún límite de tamaño para JSON (`maxPostSize` no se aplica). Conviene añadir un filtro que rechace `Content-Length` mayor de 4 KB en esa ruta.
- **I-4:** el frontend no tiene CSP ni cabeceras de seguridad (`frontend/vercel.json:1-5`), y el token vive en `sessionStorage` (`auth.service.ts:65`). Cualquier XSS lo robaría. No he encontrado `innerHTML` ni `bypassSecurityTrust*` en `frontend/src`. Está pendiente en T22, que debería incluir `connect-src` con el dominio de Render (`environment.ts:3`).
- **I-5:** `/v3/api-docs.yaml` no está cubierto por `"/v3/api-docs/**"` (`SecurityConfig.java:72`) y devuelve 401. Es un problema funcional, no de seguridad.
- **I-6:** no puedo confirmar que los hashes de `admin` y `viewer` en Render no correspondan a `admin`/`admin` ni comprobar el valor real de `CORS_ORIGINS`. Ambas cosas deberían ser criterios de T21.

## 4. Lo que está bien (controles verificados)

- **JWT:**
  - HS256 fijado al verificar (`SecurityConfig.java:126`) y al firmar (`AuthService.java:72`), así que se rechazan `none`, RS256 y otros algoritmos.
  - Se validan `exp`, `nbf` e `iss` (`:128`).
  - Caducidad de 1 h (`application.yml:51`).
  - En `demo` el secreto llega sin valor por defecto (`application-demo.yml:17`) y hay un test que lo comprueba.
  - El `jti` se emite pero no se exige (`AuthService.java:66`), coherente con el ADR.
- **Autorización:**
  - Las únicas rutas públicas son `OPTIONS`, `/actuator/health`, Swagger y `/api/v1/auth/**`.
  - El resto exige autenticación, y las escrituras fuera de `/alerts` exigen ADMIN (`SecurityConfig.java:70-77`).
  - No hay ningún `permitAll()` provisional.
- **CORS:**
  - Rechaza `*` al arrancar (`:139-142`).
  - Sin credenciales, con cabeceras y métodos explícitos, y solo expone `Retry-After` (`:143-150`).
  - En `demo` exige `CORS_ORIGINS` (`application-demo.yml:15`).
- **CSP:**
  - La política de la API es la más estricta posible (`:49-50`).
  - La de Swagger no permite `unsafe-eval` ni scripts en línea; solo concede `style-src 'unsafe-inline'` (`:56-58`). Me parece razonable: la inyección de CSS sin una vía de entrada no tiene impacto práctico.
  - No he encontrado forma de saltarse los matchers:
    - `PathPatternRequestMatcher` distingue mayúsculas y es el mismo tipo de matcher que usa `authorizeHttpRequests` con cadenas en Spring Security 7.
    - `/swagger-ui.html/` y `/Swagger-UI/…` no coinciden con ninguna regla, así que devuelven 401 con la CSP de la API.
    - `/swagger-ui` sin barra coincide con `/swagger-ui/**`.
    - `;` y `%2e%2e` los rechaza el `StrictHttpFirewall` por defecto.
- **Límite de intentos:**
  - Los intentos que ya reciben 429 no alargan el bloqueo, y no se comprueba la contraseña si hay bloqueo (`AuthService.java:42`).
  - La memoria está acotada a 10 000 claves por tipo (`LoginRateLimiter.java:29,88-99`).
  - El 429 lleva `Retry-After` redondeado hacia arriba (`TooManyRequestsException.java:12`, `GlobalExceptionHandler.java:60-68`).
  - Los 400 no cuentan.
- **Enumeración de usuarios:** el 401 del login tiene un cuerpo uniforme sin `detail` (`GlobalExceptionHandler.java:77-80`), y el 429 se aplica igual exista o no el usuario. En cuanto al tiempo de respuesta, `DaoAuthenticationProvider` aplica su protección contra ataques de tiempo. Los nombres de usuario son públicos de todos modos.
- **Errores:** no hay un manejador genérico que devuelva el mensaje de la excepción. `server.error.include-*` no está modificado, así que mantiene `never`.
- **Logs:**
  - Ninguna llamada a `log.*` registra tokens ni contraseñas (las he revisado todas).
  - `log-request-details: false` (`application.yml:17`).
  - El log de acceso usa `%U`, sin la query string (`:24`).
- **Actuator:** solo se exponen `health` e `info`, y solo `health` es pública (`application.yml:62-66`).
- **Swagger:** `SWAGGER_ENABLED=false` apaga la especificación y la interfaz (`application.yml:28-31`, test `SwaggerEnabledTest.java:68-87`). La especificación no contiene secretos: solo resúmenes, el esquema `bearerAuth` y tipos (`OpenApiConfig.java`).
- **Consultas SQL:** todas están parametrizadas (`SettlementJdbcAdapter.java:51-56`, `@Query` nativa en `HourlyPriceJpaRepository.java:17-22`). No he encontrado consultas construidas concatenando cadenas.
- **Frontend:**
  - El interceptor solo añade el token a las URL que empiezan por `API_URL` (`auth.interceptor.ts:15-21`).
  - `returnUrl` solo acepta rutas internas (`login.page.ts:13-20`).
  - La sesión caducada se descarta al arrancar (`auth.service.ts:84-92`).

## 5. Riesgos aceptados (ADR 0007) y opinión del auditor

| Riesgo aceptado | Opinión |
|---|---|
| Estado del límite en memoria, una sola instancia | **Razonable** para la demo. |
| Un login correcto reinicia el contador de la IP (quien tenga cuenta puede reiniciarlo) | **Razonable**: el límite por usuario lo acota. Con credenciales de demo públicas el efecto es nulo. Hay que tener en cuenta que M-1 hace este vector irrelevante. |
| Con la tabla llena, las claves nuevas no se registran | **Razonable** como límite de memoria. Llenarla exige unas 10 000 claves en un minuto, algo que hoy solo es viable combinándolo con M-1. |
| `jti` emitido pero no exigido | **Correcto:** sin lista de revocación, exigirlo no aporta nada. |
| Swagger público en la demo | **Aceptable:** la especificación no expone nada sensible, el interruptor funciona y tiene su propia CSP. Para un entorno con datos reales hay que ponerlo a `false`. |
| HSTS sin verificar en local | **Aceptable**, siempre que T21 lo compruebe **junto con M-3**, porque dependen de la misma configuración. |
| Token caducado vivo en SSE hasta 5 min (ADR 0004/0006) | **Aceptable**, porque el cliente cierra el stream al llegar `exp`. |
| Riesgo **no documentado** que debería añadirse | El bloqueo dirigido de cuentas (M-2). |

**Lo que no he podido verificar:** la topología real de Render (M-3, HSTS), los valores reales de las variables de entorno en Render, los permisos por defecto del `GITHUB_TOKEN` y la configuración de Dependabot en el repositorio, los CVE de las versiones fijadas, y el comportamiento en ejecución (no he ejecutado tests).

---

## 6. Decisiones (revisión posterior al informe)

Decisiones tomadas tras leer el informe. Lo corregido en T10 está en commits pequeños, cada uno con sus tests; la rama es `feat/t10-hardening-seguridad`.

### Corregido en T10

| Hallazgo | Decisión | Commit |
|---|---|---|
| M-1 | **Corregido.** `LoginRateLimiter.acquire` comprueba y cuenta el intento en un solo paso atómico y un login correcto lo deshace. Tests con 20 logins en paralelo desde una IP (solo 5 devuelven 401) y 30 desde IP distintas contra un usuario (solo 10); fallan con el comportamiento anterior. | `284a333` |
| M-2 | **Corregido.** El par (IP, usuario) con un login correcto en las últimas 24 h queda exento del bloqueo por usuario, no del de IP; mapa acotado a 10.000 entradas con purga. Riesgo residual documentado en el ADR 0007: quien entra por primera vez desde una IP nueva durante un ataque recibe 429 hasta que acaba la ventana de 1 minuto. | `12a6338` |
| B-1 | **Corregido.** `sub` y sesión usan el nombre canónico; la respuesta del login incluye `username`. | `d9ef454` |
| B-2 | **Corregido.** Un secreto de menos de 32 bytes impide arrancar (comprobado arrancando el backend real). | `7f3dc5d` |
| B-3 | **Parcial.** `WARN` al arrancar si se usa el secreto de desarrollo. El resto (que ningún perfil distinto de `demo` pueda arrancar con él) pasa a T21. | `7f3dc5d` |
| B-4 | **Corregido.** Máximo 3 streams por usuario; se cierra el más antiguo. | `0c25122` |
| B-5 | **Corregido.** Máximo 50 alertas por usuario; la 51 devuelve 409. | `1834faf` |
| B-6 | **Corregido.** `permissions: contents: read`. | `7b1ec70` |
| B-7 | **Corregido.** `actions/dependency-review-action` en las PR (`fail-on-severity: high`). Necesita el grafo de dependencias activado en el repositorio: hay que comprobarlo en Settings. | `0892b3d` |
| I-2 | **Corregido.** El bloqueo se registra una sola vez por transición y sin el nombre de usuario. | `37c1b04` |
| I-3 | **Corregido.** Cuerpos de más de 4 KB en `/auth/login` devuelven 413, con y sin `Content-Length`. | `0e302cb` |
| I-5 | **Corregido.** `/v3/api-docs.yaml` y `/v3/api-docs` son públicos. | `3ef5ceb` |

### Falso positivo

- **B-9:** el informe dice que `.env.example` no existe, pero está versionado en el repositorio, así que no se ha creado ni modificado. No se ha comprobado su contenido: queda como criterio de T21 que incluya las variables que añade T10 (`SWAGGER_ENABLED`, `JWT_ISSUER`, `LOGIN_RATE_LIMIT_WINDOW`, `LOGIN_MAX_FAILURES_PER_IP`, `LOGIN_MAX_FAILURES_PER_USERNAME`, `LOGIN_KNOWN_PAIR_TTL`).

### Pasa a T21 (despliegue en Render)

- **M-3:** comprobar que `getRemoteAddr()` es la IP real del cliente tras Render (con dos redes distintas) y, si hace falta, fijar `server.tomcat.remoteip.internal-proxies`; mismo ensayo que HSTS.
- **HSTS:** que la respuesta real por HTTPS incluya `Strict-Transport-Security` (ya es criterio de #51).
- **B-3 (perfil):** que ningún perfil distinto de `local`/`test` pueda arrancar con los secretos de desarrollo (JWT, contraseña de la base, hashes de `admin`/`viewer`).
- **B-8:** el contenedor se ejecuta como root; añadir `USER` no root y fijar las imágenes base.
- **I-6:** comprobar en Render que los hashes de `admin` y `viewer` no son los de desarrollo y que `CORS_ORIGINS` es el dominio real.
- **B-9:** revisar que `.env.example` incluye las variables nuevas (ver arriba).

### Pasa a T22 (frontend en Vercel)

- **I-4:** CSP y cabeceras de seguridad en `frontend/vercel.json`, con `connect-src` limitado al dominio del backend. El token sigue en `sessionStorage`, así que la CSP es la defensa frente a un XSS.

### Sin acción

- **I-1:** `page` sin límite superior; impacto despreciable.

### Notas

- La sección 2 y las anteriores se conservan tal como las entregó el auditor; el estado actual de cada hallazgo es el de esta sección.
- Coste de B-4, resuelto después: con más de 3 pestañas del mismo usuario, la cerrada reconectaba y cerraba a otra, y se turnaban. Ahora el servidor avisa con un evento `replaced`; el cliente no reconecta y muestra «Abierto en otra pestaña» con un botón «Reconectar aquí». Hay tests de cliente con 4 y con 10 pestañas simuladas (sin reconexiones en bucle) y un e2e con 4 pestañas reales.

---

## 7. Revisión de código (`code-reviewer`)

Pasada del subagente `code-reviewer` sobre la rama antes del merge: 0 críticos, 6 mejoras y varios detalles. Se corrigen todos salvo los dos de diseño, que se documentan.

| Hallazgo | Decisión | Commit |
|---|---|---|
| 4. El filtro del tope de cuerpo comparaba la URI sin decodificar (`/auth/%6cogin` con 5 KB daba 200) | **Corregido** y comprobado contra el backend real. Revisados el resto de filtros y matchers: ninguno más lee la URI cruda. | `fix(security): el tope del cuerpo del login compara la ruta decodificada` |
| 1. `send()` solo capturaba `IOException`; un emitter completado cortaba el reparto y subía al listener de Kafka | **Corregido.** | `fix(notifications): un suscriptor completado no corta el reparto de avisos` |
| 2. `replaced` se enviaba de forma síncrona desde el hilo de la petición | **Corregido:** el aviso y el cierre van al pool del latido. | `fix(notifications): el aviso replaced y el cierre del stream expulsado van en segundo plano` |
| 3. Streams zombi tras un corte de red cuentan como una conexión más | **Documentado** como límite conocido en el ADR 0007. | mismo commit |
| 5. `LoginRateLimiter` exponía una API que producción no usa | **Corregido:** `checkAllowed` y `recordFailure` privados; tests reescritos con `acquire`. | `refactor(security): el limitador de login solo expone acquire y recordSuccess` |
| 6. Con el registro de bloqueos lleno se escribía un aviso por petición | **Corregido.** | `fix(security): con el registro de bloqueos lleno no se escribe un aviso por petición` |
| Detalles | **Corregidos:** `Clock` en `AuthService` y `recordSuccess` tras validar el rol; constantes de `AuthController`; imports de `SecurityConfig`; `getReader` del filtro; lock privado; `./mvnw` en la CI. | un commit por cambio |

Durante la corrección se detectaron dos cosas más, también resueltas: los `@WebMvcTest` que cargan el controlador del stream necesitaban el bean del ejecutor (`SseExecutorTestConfig`), y el test concurrente de altas de stream no detectaba la ausencia del lock; se reescribió para medir lo que el lock evita de verdad (avisos duplicados al mismo stream).

