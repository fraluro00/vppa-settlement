# ADR 0007 — Hardening de seguridad tras la auditoría (T10)

**Fecha:** 2026-12-01  
**Estado:** Aceptado (se completa durante T10)

## Contexto

El security-auditor de T9 dejó hallazgos de nivel medio y bajo que no bloqueaban la demo. T10 los cierra; este ADR recoge las decisiones que merece la pena poder consultar después.

## Decisiones

### Límites de tamaño de la entrada

- `counterparty` admite hasta 120 caracteres, la longitud de la columna `VARCHAR(120)`. Antes, un valor más largo llegaba a la base y daba un 500.
- El usuario del login admite hasta 64 caracteres y la contraseña hasta **72 bytes en UTF-8**, no caracteres: bcrypt solo usa los 72 primeros bytes y un carácter puede ocupar de 1 a 4 (`@MaxUtf8Bytes`). El `maxlength` del navegador cuenta caracteres, así que solo orienta; el servidor decide.
- Alertas no tiene campos de texto (umbral y dirección), así que no necesita `@Size`.

### JWT con `iss` y `jti`

- El login emite los tokens con `iss` (`app.security.jwt-issuer`, `ppa-settlement` por defecto) y el decoder valida el emisor además de la caducidad. Un token firmado con nuestra clave pero sin `iss`, o con otro, devuelve 401.
- Efecto en el despliegue: las sesiones abiertas antes del cambio (tokens sin `iss`) dejan de valer. El frontend avisa de que la sesión ha caducado y vuelve al login. Los tokens duran 1 hora, así que el efecto es corto.
- **`jti`: solo se emite, no se exige.** Cada token lleva un `jti` aleatorio (UUID), pero el decoder no comprueba que exista ni el servidor lo guarda. Sin una lista de revocación (o de tokens usados), exigirlo no aporta nada: solo quien tiene el secreto puede firmar un token, y esa misma persona puede firmarlo con `jti`. Se emite para poder correlacionar un token en los logs y para que una revocación futura se apoye en él sin cambiar el formato de los tokens. Si algún día se añade revocación, habrá que guardar los `jti` revocados hasta su `exp`, rechazarlos en el decoder y exigir entonces que el `jti` esté presente.

### Cabeceras de seguridad de la API

- Spring Security ya enviaba `X-Content-Type-Options: nosniff`, `Cache-Control: no-cache, no-store, max-age=0, must-revalidate` (con `Pragma` y `Expires`) y `X-Frame-Options: DENY` en todas las respuestas, también en el login, el 401 y el 403. No cambia su valor, pero ahora están declaradas en `SecurityConfig` para que quitarlas sea una decisión explícita, y un test comprueba cada una en las respuestas 200, 400, 401, 403, el preflight de CORS y el stream.
- Se añade `Referrer-Policy: no-referrer`: el hallazgo C-1 de T9 era, entre otras cosas, el token filtrándose por el `Referer`.
- **Content-Security-Policy:** la API devuelve JSON y streams, nunca un documento que cargue recursos, así que lleva `default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'`. Swagger UI sí es un documento con scripts y estilos propios y no funcionaría con esa política: sus rutas (`/swagger-ui/**` y `/swagger-ui.html`) llevan otra que solo permite recursos del propio origen (`script-src 'self'`, sin `unsafe-eval`). Los estilos en línea (`style-src 'unsafe-inline'`) son los que inserta Swagger UI al arrancar y es la única concesión. Comprobado en un navegador: la interfaz carga, un «Try it out» devuelve 200 y no hay ninguna violación de la política.
- Los 401 y 403 escritos por el propio filtro de seguridad salían con `charset=ISO-8859-1`; ahora van en UTF-8.
- **HSTS (`Strict-Transport-Security`):** Spring Security lo emite por defecto, pero solo en peticiones que considera seguras (HTTPS). En Render el TLS termina en el proxy y a la aplicación llega HTTP; con `server.forward-headers-strategy=native` (que se activa también por el límite de intentos, para ver la IP real del cliente) Tomcat lee `X-Forwarded-Proto` y la petición pasa a ser segura, así que la cabecera debería salir sin más configuración. No se puede comprobar en local (no hay HTTPS): se verifica contra el despliegue real en T21, que lo recoge como criterio de aceptación.
- **Fuera de este ADR:** las cabeceras de la aplicación Angular, que se sirve desde Vercel y se configuran en `frontend/vercel.json` (T22).

### Límite de intentos de login

- **Qué cuenta:** solo los intentos fallidos (401), en una ventana deslizante de 1 minuto: **5 por IP** y **10 por usuario**. La IP frena a quien prueba muchas combinaciones; el usuario frena un ataque repartido entre muchas IP contra una misma cuenta (de ahí que el tope por usuario sea mayor: un usuario legítimo que se equivoca no debería bloquear a otros, pero tampoco hay que permitir miles de intentos). Los 400 de validación no cuentan.
- **Login correcto:** reinicia los contadores de esa IP y de ese usuario, así que los usuarios legítimos y los e2e (que solo hacen logins correctos) nunca llegan al límite.
- **Intento reservado de forma atómica:** el límite se comprueba y el intento se cuenta (como fallo) en un solo paso antes de verificar la contraseña, y un login correcto lo deshace. Comprobar primero, verificar con bcrypt y contar después dejaba pasar a todas las peticiones en vuelo a la vez (la auditoría de T10 lo demostró con ráfagas en paralelo); ahora 20 logins simultáneos desde una IP dejan pasar exactamente 5.
- **Pares (IP, usuario) conocidos:** el límite por usuario permite a cualquiera dejar fuera a una cuenta cuyo nombre es público (`admin`) gastándole los 10 intentos desde otras IP. Para que eso no bloquee al usuario legítimo, el par (IP, usuario) que haya hecho un login correcto en las últimas 24 h queda **exento del bloqueo por usuario** (sus fallos siguen contando para los demás). No lo está del límite por IP: quien comparte IP con él sigue limitado a 5 fallos por minuto. El mapa de pares recordados tiene el mismo tope de 10.000 entradas, que se purgan al caducar.
- **Al bloquear:** `429 Too Many Requests` con `Retry-After` (segundos, redondeados hacia arriba) y el mismo dato en el cuerpo (`retryAfterSeconds`). Bloqueado, ni siquiera se comprueba la contraseña: un 200 con la clave correcta le diría al atacante que acertó. Los intentos rechazados no alargan el bloqueo. `Retry-After` va en `Access-Control-Expose-Headers` para que el frontend pueda leerlo; el login muestra «Demasiados intentos fallidos. Espera N s…».
- **Usuario normalizado:** sin espacios en los bordes y en minúsculas, para que «Admin» no esquive el límite de «admin».
- **Configurable** (`LOGIN_RATE_LIMIT_WINDOW`, `LOGIN_MAX_FAILURES_PER_IP`, `LOGIN_MAX_FAILURES_PER_USERNAME`, `LOGIN_KNOWN_PAIR_TTL`) y con reloj inyectable para probarlo sin esperas.
- **IP real:** `server.forward-headers-strategy=native`. Tomcat solo confía en `X-Forwarded-For` si la petición llega de un proxy interno (loopback, redes privadas), y toma la IP más a la derecha que no es de confianza, que es la que añade Render. Un cliente que falsee la cabecera desde fuera no cambia su IP. En local, desde loopback, sí se puede falsear; no importa porque el límite por usuario sigue aplicando.
- **Límites conocidos, aceptados:**
  - Quien intenta entrar por primera vez (o desde una IP nueva) mientras alguien está gastando los intentos de su usuario recibe un 429 hasta que acabe la ventana de 1 minuto; la exención solo protege a quienes ya habían entrado bien. Es el coste de mantener un freno por usuario; un retardo progresivo en lugar de un bloqueo total sería la alternativa si hiciera falta. Un login correcto de un par conocido reinicia el contador del usuario y desbloquea a los demás.
  - El estado está en memoria: se pierde al reiniciar y no se comparte entre instancias. Sirve para una sola instancia (la demo); con varias habría que moverlo a un almacén compartido.
  - Quien tenga una cuenta válida puede reiniciar su contador de IP haciendo un login correcto entre intentos fallidos. Lo acota el límite por usuario cuando ataca una cuenta concreta; un ataque repartido entre muchos usuarios desde una IP con una cuenta propia quedaría como el límite por IP lo permita.
  - Peticiones legítimas simultáneas desde una misma IP (p. ej. muchas personas tras una NAT haciendo login a la vez) también reservan intento mientras se verifican: más de 5 a la vez recibirían un 429. En la demo no es realista.
  - El registro de bloqueos del log tiene el mismo tope: cuando se llena, se escribe un único aviso («el registro de bloqueos está lleno») y no uno por petición hasta que caduquen las entradas.
  - Para que un atacante que inventa usuarios no haga crecer la memoria, se siguen como máximo 10.000 claves por tipo (`app.security.login-rate-limit.max-tracked-keys`); con la tabla llena (tras purgar las caducadas) las claves nuevas no se registran y solo actúa el otro contador.

### Swagger UI público en la demo

- `/swagger-ui/**` y `/v3/api-docs/**` son públicos (`permitAll`), también en el perfil `demo`. Es una decisión deliberada: la especificación describe una API que no esconde nada por no publicarla (la seguridad está en la autenticación, no en el desconocimiento), y para el evaluador de la prueba técnica poder explorarla y probarla con el botón «Authorize» tiene más valor que el riesgo, que es bajo: no hay datos reales ni secretos en la demo, y la especificación no contiene ningún valor sensible.
- Se puede apagar sin cambiar código: `SWAGGER_ENABLED=false` desactiva la interfaz y la especificación (devuelven 404). Por defecto está activo, porque es lo que se quiere en local y en la demo; un despliegue con datos reales debería ponerlo a `false`.
- La interfaz lleva su propia CSP (ver arriba) y, como el resto de la API, no admite ser enmarcada.

### Revisión de dependencias

- **Dependabot** (`.github/dependabot.yml`) en lugar de OWASP dependency-check: no hay que mantener una base de datos de CVE ni un job lento, y propone la actualización además de avisar. Semanal, con `open-pull-requests-limit: 3` por ecosistema (Maven en `/backend`, npm en `/frontend` y `/e2e`, y GitHub Actions) para no saturar el tablero.
- **BOM:** casi todo el backend lo gestiona la BOM de Spring Boot, que se actualiza con Boot. La única versión fijada fuera de ella es `springdoc` (3.0.0 al escribir esto; Dependabot propondrá la nueva).
- **`actions/dependency-review-action`** en las PR (job `dependency-review`, `fail-on-severity: high`): cubre Maven, que `npm audit` no ve, y falla antes de fusionar una dependencia con una vulnerabilidad alta o crítica conocida. Necesita el grafo de dependencias activado en el repositorio.
- **`npm audit --audit-level=high`** en la CI, en `frontend` y en `e2e` (en `frontend` incluye las dependencias de desarrollo, que son la cadena de build). Hoy da 0 vulnerabilidades en ambos. En `e2e` hay un job propio, `e2e-dependencies`, que también ejecuta `npm ci` para comprobar que el lockfile es reproducible; T23 añadirá el job de Playwright.

### Correcciones tras la segunda auditoría (`docs/reviews/seguridad-T10.md`)

- **Cuerpo del login limitado a 4 KB:** `POST /api/v1/auth/login` es público y Jackson leía el cuerpo entero antes de validarlo. `LoginBodySizeLimitFilter` devuelve 413 por `Content-Length` (sin leer nada) o, si no hay cabecera (chunked), leyendo como mucho 4 KB + 1 byte. No cuenta como intento fallido. La ruta se compara decodificada, con el mismo tipo de matcher que `SecurityConfig`: `/api/v1/auth/%6cogin` también está limitada (con la URI sin decodificar se saltaba el tope).
- **`sub` canónico:** el token y la sesión usan el nombre del usuario autenticado, no lo escrito en el formulario: `InMemoryUserDetailsManager` no distingue mayúsculas y «ADMIN» repartía las alertas de una misma persona entre dos propietarios. La respuesta del login incluye `username`.
- **Secreto JWT:** menos de 32 bytes (en UTF-8) y la aplicación no arranca, con un mensaje que no incluye el valor. Con el secreto de desarrollo, que es público, arranca con un `WARN`. El perfil `demo` sigue sin valor por defecto; que ningún otro perfil pueda arrancar con el secreto público (el hallazgo B-3 completo) se aborda en T21.
- **Streams SSE:** máximo 3 por usuario; al abrir el cuarto se cierra el más antiguo. Antes de cerrarlo el servidor le manda el evento `replaced`: el cliente que lo recibe no reconecta (si lo hiciera, con más de 3 pestañas se turnarían sin fin, cerrándose unas a otras) y el indicador muestra «Abierto en otra pestaña» con un botón «Reconectar aquí». Al pulsarlo esa pestaña recupera el stream y, a su vez, sustituye a la más antigua de las demás; como el servidor no reenvía lo ocurrido mientras tanto, la apertura cuenta como reconexión y las pantallas recargan sus datos. Si no se puede avisar al cliente (la conexión ya estaba rota), se cierra igual y reconecta con backoff.
  - **El aviso y el cierre van en el pool del latido, no en el hilo de la petición:** escribir en el socket de un cliente lento o medio muerto puede bloquear, y no debe retrasar la apertura del stream nuevo. El stream expulsado se retira de la lista en el acto (no recibe más avisos) y su `replaced` y su cierre se hacen en segundo plano; si el pool está parado (apagado), se cierra en el momento.
  - **Límite conocido, los streams zombi:** cuando una pestaña reconecta tras un corte de red, su stream anterior puede seguir registrado hasta que el latido lo detecte (unos 20 s) y cuenta como uno más. Con tres pestañas abiertas, la que reconecta ocuparía temporalmente un cuarto hueco y se expulsaría a otra pestaña sin que haya habido cuatro reales; esa pestaña muestra «Abierto en otra pestaña» y puede recuperar el stream con el botón. Se acepta para no complicar el protocolo; si molestara, la salida es subir el tope a 4 o que el cliente envíe un identificador de pestaña con el que el servidor sustituya su propio stream zombi.
- **Alertas:** máximo 50 por usuario; la 51 devuelve 409 con un mensaje claro y la pantalla lo muestra. El alta es `synchronized` para que el tope sea exacto; con varias instancias habría que mover el control a la base de datos.
- **Swagger:** `/v3/api-docs.yaml` y `/v3/api-docs` (sin barra final) también son públicos, de modo que el interruptor `SWAGGER_ENABLED` apaga exactamente lo que abre.
- **CI:** el workflow declara `permissions: contents: read` y las PR pasan por `dependency-review`.

