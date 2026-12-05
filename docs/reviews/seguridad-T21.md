# Auditoría de seguridad previa al despliegue (T21): backend en Render contra Aiven

**Fecha:** 2026-12-05
**Rama:** `feat/t21-despliegue-render`
**Commits revisados:** no tenía Bash, así que no pude ejecutar `git log main..HEAD` ni `git diff main...HEAD`. Revisé el estado actual de los ficheros que cambia la rama. Los commits que conozco son los últimos cinco del estado de git: `098a07e`, `f3cb094`, `a9b74ef` (perfil demo), `13aa523` (SSL de Kafka en todos los clientes) y `a9ee750` (rutina de la demo y `wake-demo.sh`). No puedo garantizar que la rama no tenga más commits.
**Método:** solo lectura del código y los tests. No ejecuté tests, la aplicación ni la imagen.
**No pude leer:** `.env.example`, porque una regla de permisos deniega el acceso. No sé lo que contiene.
**Autor:** agente `security-auditor` (informe guardado sin cambios; las decisiones tomadas a partir de él irán aparte, al final).

## 1. Resumen ejecutivo

| Severidad | Nº |
|---|---|
| Crítico | 0 |
| Alto | 0 |
| Medio | 1 |
| Bajo | 7 |
| Informativo | 8 |

**Conclusión:** no hay ningún hallazgo crítico ni alto abierto, así que **según el criterio de T21 el despliegue no se bloquea**.

- **M-1:** la conexión a PostgreSQL cifra pero no verifica el certificado del servidor (`sslmode=require`). No bloquea el despliegue, pero cuesta poco corregirlo y conviene hacerlo antes.
- **B-2:** el B-3 de T10 sigue abierto, aunque T10 lo pasó a T21. Ningún control impide arrancar sin el perfil `demo` con los valores de desarrollo del `application.yml` base. Solo hay un `WARN`.
- **Sin comprobar hasta desplegar:** cómo entrega Render la IP del cliente y con qué permisos monta `/etc/secrets`. En los dos casos el fallo es seguro: el login comparte contador (molesto, pero no se puede suplantar nada) o la aplicación no arranca y dice por qué.

## 2. Los cinco puntos pedidos

### Punto 1 · `REMOTE_IP_INTERNAL_PROXIES` y los proxies de confianza
**Veredicto: correcto.** Queda un riesgo residual bajo (B-7) y una parte que solo se comprueba desplegando.

**Configuración:**
- `application.yml:23` fija `forward-headers-strategy: native`.
- `application-demo.yml:43` repite la lista por defecto de Tomcat y se puede cambiar con una variable.
- `DemoProfileConfigTest.java:186-192` comprueba que es igual a `new RemoteIpValve().getInternalProxies()`, así que en los tests (perfil base) y en `demo` el valor efectivo es el mismo.
- `AuthController.java:36` pasa `request.getRemoteAddr()` al limitador.
- No hay ninguna lectura manual de `X-Forwarded-*` en `backend/src/main` (lo busqué).

**¿Es razonable el rango por defecto para Render?**
- La válvula solo mira la IP del par TCP que conecta con el contenedor. En Render ese par es siempre el proxy de Render, nunca el cliente.
- Para suplantar `X-Forwarded-For` o `X-Forwarded-Proto` habría que abrir una conexión TCP directa al contenedor desde 10/8, 172.16/12, 192.168/16, 100.64/10, 169.254/16, loopback o fc00::/7.
- Según el ADR 0008, el servicio gratuito no recibe tráfico de la red privada. No puedo verificarlo.
- Aunque alguien lo consiguiera, el impacto es pequeño:
  - Rotando IP falsas se salta el límite **por IP**, pero el límite **por usuario** (10 por minuto, `application.yml:60`) se sigue aplicando.
  - Un `X-Forwarded-Proto: https` falso solo hace que se emita HSTS sobre HTTP, lo que no daña a nadie.
- Ese rango es una justificación razonable.

**Selección de la IP:** RemoteIpValve recorre `X-Forwarded-For` de derecha a izquierda, se salta los proxies de confianza y se queda con la primera IP que no lo es. Lo que el cliente ponga a la izquierda de lo que añade el proxy no cuenta. Lo comprueba `RemoteIpTrustedProxyIT.java:59-66`.

**¿Prueban los tests lo que dicen?** Sí, en lo que pueden probar.
- Se conectan desde localhost, que es de confianza, y simulan al proxy enviando ellos la cabecera.
- `RemoteIpTrustedProxyIT` comprueba contadores separados por IP (`:50-57`), que una IP falsa a la izquierda no esquiva el límite (`:59-66`) y que hay HSTS con `X-Forwarded-Proto` y no sin él (`:68-79`).
- `RemoteIpUntrustedProxyIT` restringe la lista a `10.255.255.254/32` (`:23`) y comprueba que todos comparten contador y no hay HSTS (`:45-60`).
- Lo que no prueban es la topología de Render. Eso es imposible en un test.

**Verificación M-3 del README (`README.md:139-146`):** es adecuada. Usa dos redes distintas, la IP del log y un `X-Forwarded-For` falso con su resultado esperado, y comprueba HSTS en `:138`.

**Lo que no se sabe sin desplegar:** la IP de origen del proxy de Render, si delante hay una CDN y si Render añade la IP del cliente a `X-Forwarded-For` o la sustituye. El diseño es seguro en los dos escenarios:
- **Proxy dentro del rango de confianza:** cada cliente tiene su propio contador y hay HSTS.
- **Proxy fuera del rango:** todos comparten contador, lo que permite una denegación de servicio del login, y no hay HSTS. Pero no se puede suplantar la IP.

El riesgo aparece al **corregir** el segundo escenario poniendo rangos públicos en la lista de confianza. Ver B-7.

### Punto 2 · `/actuator/health/**` y los detalles
**Veredicto: correcto para la exposición de datos.** Hay un hallazgo bajo de coste (B-1) y huecos en los tests (I-3).

**Configuración:**
- `SecurityConfig.java:78-79` deja públicas `/actuator/health` y `/actuator/health/**`.
- `application.yml:83-84` fija `show-details: when-authorized` y `roles: ADMIN`.
- `show-components` no está definido, así que hereda el valor de `show-details`.

**Qué ve cada uno:**
- **Anónimo:** solo `status` en la raíz, en `liveness` y en `readiness` (`HealthEndpointsIT.java:43-58,90-96`). Los componentes sueltos `/actuator/health/db` y `/actuator/health/kafka` devuelven algo distinto de 200 (`:77-81`).
- **VIEWER:** tampoco ve componentes en `readiness` (`:60-65`). VIEWER no está probado en la raíz, en los componentes sueltos ni en `/actuator/health/readiness/db` (I-3).
- **ADMIN:** ve los componentes con sus detalles (`:67-75,83-88`):
  - `db`: tipo de base de datos y consulta de validación.
  - `kafka`: `clusterId` y número de nodos (`KafkaHealthIndicator.java:59`).
  - Probablemente también `diskSpace` (ruta `/app`, espacio libre) y `ssl`. El indicador `ssl` de Boot muestra el sujeto, el emisor y la caducidad de los certificados del bundle `kafka`. No lo he comprobado en Boot 4.1.
  - Ninguno de esos detalles contiene credenciales.

**`KafkaHealthIndicator`:**
- Cuando falla, publica solo el nombre simple del tipo de excepción (`:63-66`), nunca el mensaje. Así no se filtran hosts ni rutas.
- `clusterId` es un identificador opaco, no un secreto.
- Las propiedades del cliente las da `KafkaAdmin`, que lleva el bundle SSL (`HealthConfig.java:22`, `KafkaSslBundleConfigTest.java:52-61`).

**Coste de una sonda anónima repetida:**
- Kafka: la caché es de 30 s y también guarda el resultado DOWN (`KafkaHealthIndicator.java:47-50`).
- Base de datos: **no hay caché**. Cada petición anónima a `/actuator/health` o a `/readiness` toma una conexión del pool de Hikari (5 conexiones, `application-demo.yml:11`) y hace un viaje de ida y vuelta a Aiven.
- Ver B-1.

### Punto 3 · El resto de `/actuator` sigue cerrado
**Veredicto: correcto.**

- `application.yml:70` solo expone `health` e `info`. `env`, `beans`, `heapdump`, `threaddump`, `prometheus` y los demás no están expuestos, así que ni siquiera tienen ruta.
- `anyRequest().authenticated()` es la última regla (`SecurityConfig.java:84`). Ninguna regla anterior abre `/actuator/**`:
  - Las reglas de `/api/v1/**` no lo cubren.
  - `/actuator/healthz` y `/actuator/health-extra` no casan con la regla pública (`ActuatorSecurityRulesTest.java:58-63`).
- **Sin token:** 401 en todo lo que no sea health.
- **Con un token cualquiera de VIEWER:**
  - Accede a `/actuator` (índice de enlaces) y a `/actuator/info`. `info` está vacío porque `pom.xml:127-130` no genera `build-info` y no hay plugin de git. Los contribuidores `env`, `java`, `os` y `process` están desactivados por defecto en Boot 3 y posteriores (sé esto por cómo funciona Boot, no lo he leído en el código del proyecto).
  - Los endpoints no expuestos devolverían 404.
- **Limitación del test:** `ActuatorSecurityRulesTest` usa un controlador falso con las mismas URL (`:26-34`). Prueba las reglas de seguridad, pero no la exposición real. Ver I-3.

### Punto 4 · Valores por defecto en el perfil `demo`
**Veredicto: correcto para el perfil `demo`.** B-2 sigue abierto (Bajo) y B-5 está sin verificar (Bajo).

**Variables obligatorias:**
- Sin valor por defecto: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `KAFKA_BOOTSTRAP`, `JWT_SECRET`, `ADMIN_PASSWORD_HASH`, `VIEWER_PASSWORD_HASH` y `CORS_ORIGINS` (`application-demo.yml:6-8,29,46-50`).
- Tests que lo vigilan:
  - `DemoProfileConfigTest.java:83-89`: ningún placeholder lleva valor por defecto salvo los permitidos.
  - `:91-113`: cada variable que falta impide resolver su propiedad.

**Rutas de los certificados con valor por defecto (`:24-27`):**
- No contienen ningún secreto: son rutas absolutas fijas y solo Render escribe en `/etc/secrets`.
- Si el fichero no existe o no se puede leer, el bundle falla al arrancar y el contexto no levanta. El ADR dice que se probó; yo no lo he visto ejecutarse.
- No hay forma de cargar un certificado no previsto sin controlar las variables o el sistema de ficheros.
- El truststore solo contiene `ca.pem`, la CA de Aiven, así que el cliente solo confía en esa CA y no en las del sistema. Eso es bueno.

**`PORT` y `REMOTE_IP_INTERNAL_PROXIES`:** no son secretos. Poner en la segunda un valor demasiado amplio, como `0.0.0.0/0`, sería un error de operación. Ver B-7.

**Contenido en `base64:`:**
- La clave privada pasaría a estar en el entorno del proceso: el panel de Render y `/proc/1/environ`, legible por el mismo uid 10001, que ya podría leer el fichero de todos modos.
- `/actuator/env` no está expuesto y Boot oculta los valores por defecto.
- El riesgo real son los mensajes de error si el valor llega mal formado. Ver B-5.

**Secretos de desarrollo del `application.yml` base** (`:5-7`, `:52`, `:63-64`):
- Con `SPRING_PROFILES_ACTIVE=demo` (`Dockerfile:33`, `README.md:116`) no quedan activos.
- Si en Render alguien define `SPRING_PROFILES_ACTIVE` vacío o con otro valor, **cada variable que no esté definida en Render toma su valor de desarrollo**. Entre ellas, el secreto JWT público, con el que cualquiera podría firmar un token de ADMIN.
- `SecurityConfig.java:145-148` solo escribe un `WARN`. `DemoProfileConfigTest.java:123-130` incluso comprueba que el perfil por defecto mantiene esos valores.
- Si todas las variables del README están definidas, se usan las reales aunque falte el perfil, porque el base también lee `${JWT_SECRET:…}`. El riesgo existe, pero exige dos errores de configuración a la vez. Ver B-2.

**Logs de arranque:**
- Un placeholder sin resolver solo nombra la variable.
- Un secreto JWT corto solo informa de su longitud (`SecurityConfig.java:141-143`).
- Kafka registra sus `*Config values` con las propiedades de tipo contraseña como `[hidden]`. La clave del `SslBundle` aparece solo por su nombre, como configuración desconocida.
- Flyway y Hikari registran como mucho la URL JDBC.

**`.env.example`:** **no pude leerlo** (permiso denegado). No puedo afirmar nada sobre su contenido.

### Punto 5 · El Dockerfile y los permisos sobre `/etc/secrets`
**Veredicto: correcto.** Hay dos hallazgos bajos (B-3 y B-4) y el escenario de permisos queda sin verificar.

**Usuario no root:**
- `USER 10001:10001` es numérico (`Dockerfile:27`), así que Kubernetes y Render no pueden confundirlo con un nombre.
- No hay ningún `USER root` (lo comprueba `DemoProfileConfigTest.java:216-223`).

**Permisos de `/app`:**
- `COPY --chown=app:app` (`:26`) y `adduser -h /app` (`:24`) dejan el código y el directorio **escribibles por el usuario que ejecuta la aplicación**. Ver B-3.

**Contexto e imagen:**
- Solo se copian `.mvn`, `mvnw`, `pom.xml` y `src` (`:10-13`). Nunca `COPY .`.
- `.dockerignore:6-15` excluye `.env*`, `*.pem`, `*.key`, `*.cert`, `*.crt`, `*.p12`, `*.jks` y otros. Aunque Render dejara los Secret Files en la raíz del contexto, ni el `.dockerignore` ni los `COPY` los meterían en la imagen. No sé si Render hace eso.
- El `ca.pem` de pruebas está en `src/test` y queda excluido (`:5`).
- La imagen final solo lleva el JRE y el jar extraído.

**Cadena de suministro:**
- Las dos imágenes base van fijadas por digest (`:7,22`) y Dependabot las actualiza (`dependabot.yml:27-33`).
- El wrapper descarga Maven sin suma de comprobación. Ver B-4.

**Permisos de `/etc/secrets`** (no están documentados; solo se puede saber desplegando):

| Escenario | Qué ocurre |
|---|---|
| A. Legibles por todos (0444/0644) | Funciona. En el contenedor solo corre la aplicación, así que no hay exposición adicional. |
| B. Solo root (0400/0600 root:root) | El bundle PEM no se puede leer y el arranque falla con `Error reading certificate or key from file …` (`README.md:152`). La instancia nunca pasa `liveness`. Es un fallo seguro: no arranca a medias ni sin TLS. |
| C. Propietario arbitrario con 0640 | Igual que B. |

Alternativas si se da el escenario B o C:
1. **Variables `KAFKA_CA`, `KAFKA_CERT` y `KAFKA_KEY` con `base64:`. Es la que recomiendo.**
   - No cambia la imagen ni el usuario.
   - La clave queda en el entorno del proceso, igual de visible para quien entre en el panel de Render que un Secret File.
   - Riesgo: B-5, si el valor llega mal formado.
2. **Arrancar como root y bajar privilegios** (un script de entrada que copie los ficheros a `/tmp` con propietario 10001 y haga `exec su-exec 10001 java …`). **No la recomiendo:**
   - Añade `su-exec` o `gosu` y un script que se ejecuta como root.
   - Si el `exec` fallara, el proceso seguiría como root.
   - Rompe el test de `USER`.

**Endurecimiento que falta:**
- Código y directorio de la aplicación propiedad de root (B-3).
- Imagen base sin shell (distroless) en lugar de Alpine (I-6).
- Render no permite raíz de solo lectura ni `--cap-drop`, así que no se puede exigir.
- No echo en falta ninguna cabecera HTTP: ya hay CSP, nosniff, `frame-options`, `Referrer-Policy`, `Cache-Control` y HSTS (este último condicionado a `X-Forwarded-Proto`).

## 3. Resto de la rama

**`KafkaClientSettings`, `KafkaProducerConfig`, `KafkaConsumerConfig`, `KafkaTopicsConfig`:**
- El bundle y el protocolo se aplican al productor (`KafkaProducerConfig.java:22`), a la plantilla del DLT (`KafkaConsumerConfig.java:44`) y a los dos consumidores (`:80`, `:100`).
- El `KafkaAdmin` es el de Boot (`KafkaTopicsConfig.java:13-16`).
- `KafkaSslBundleConfigTest.java:52-99` lo comprueba con los beans reales.
- En `demo`, `security.protocol: SSL` está fijado en el YAML (`application-demo.yml:31`) y no depende de ninguna variable. Solo una variable explícita, `SPRING_KAFKA_SECURITY_PROTOCOL`, podría cambiarlo.
- `KafkaClientSettings.java:26` no propaga un protocolo vacío. Es correcto, porque Boot ya lo resuelve.
- **Verificación del nombre de host:** nadie sobrescribe `ssl.endpoint.identification.algorithm` (lo busqué en `backend/src`), así que se mantiene el valor por defecto de Kafka (`https`), que `SslBundleSslEngineFactory` recibe al crear el motor del cliente. Esto último lo sé por cómo funciona Boot, no lo he leído en su código, y ningún test lo fija. Ver I-8.

**`SseHeartbeatConfig`:**
- Recrea `taskScheduler` y `applicationTaskExecutor` con los builders de Boot (`:27-42`). Mantienen la configuración por defecto de Boot, cuya cola de tareas no tiene límite (I-4).
- El pool del latido está acotado a 4 hilos (`:45-51`).
- No veo ningún riesgo nuevo.

**`scripts/wake-demo.sh`:**
- No hay inyección de comandos: no usa `eval`, la URL va entre comillas como un único argumento (`:23`) y el plazo se valida como número (`:18`).
- No imprime cuerpos ni tokens.
- Dos detalles menores (I-5):
  - Acepta `http://`.
  - Una «URL» que empiece por `-` se interpretaría como opción de `curl`. Solo afectaría a quien lo ejecuta.

**README:**
- Hay contraseñas en la línea de comandos (B-6).
- El procedimiento de corrección de M-3 no advierte del riesgo de confiar en rangos públicos (B-7).
- Pide quitar el nivel DEBUG de RemoteIpValve al terminar (`:150`). Es correcto: ese log contiene IP de usuarios.

**`.github/dependabot.yml`:** cubre Maven, npm (frontend y e2e), Docker y GitHub Actions. Es correcto.

## 4. Hallazgos nuevos

### M-1 · Medio · PostgreSQL con TLS sin verificar el servidor
**Dónde:** `application-demo.yml:6` (comentario) y `README.md:117` (`?sslmode=require`)

**Descripción:** con pgjdbc, `sslmode=require` cifra la conexión pero no valida la cadena del certificado ni el nombre del host. Solo lo haría si existiera `~/.postgresql/root.crt`, y en la imagen no existe. Kafka, en cambio, sí fija la CA de Aiven.

**Explotación:** alguien en la ruta de red entre Render y Aiven, o capaz de falsificar el DNS de la instancia de Render, se hace pasar por el servidor con cualquier certificado. Captura `DB_USER` y `DB_PASSWORD` y lee o modifica contratos y liquidaciones. Es improbable, pero el impacto es el acceso completo a la base de datos.

**Corrección:** en la variable de Render, sin cambiar código:
```diff
- jdbc:postgresql://<host>:<puerto>/defaultdb?sslmode=require
+ jdbc:postgresql://<host>:<puerto>/defaultdb?sslmode=verify-full&sslrootcert=/etc/secrets/ca.pem
```
- Aiven suele usar una CA por proyecto, así que es probable que sirva el mismo `ca.pem` que el de Kafka. Compruébalo en la consola.
- Si no es la misma, añade un Secret File `pg-ca.pem`.
- El fichero tiene el mismo problema de permisos que el resto de Secret Files (punto 5).
- Actualiza el comentario de `application-demo.yml:6` y `README.md:117`.

### B-1 · Bajo · Las sondas públicas consultan la base de datos sin caché, y la de Kafka bloquea con un cerrojo
**Dónde:** `application.yml:80-81`, `KafkaHealthIndicator.java:45-58`, `application-demo.yml:11,38`

**Descripción:**
- Cada petición anónima a `/actuator/health` o a `/readiness` toma una conexión de un pool de 5 y hace un viaje de ida y vuelta a Aiven.
- Si la base de datos no responde (Aiven apagado), cada sonda puede esperar hasta el `connectionTimeout` de Hikari, 30 s por defecto, ocupando uno de los 25 hilos de Tomcat.
- Con Kafka caído, `health()` es `synchronized` y puede tardar hasta 2 × 3 s. Durante ese tiempo, todas las sondas concurrentes esperan en el cerrojo una vez cada 30 s.

**Explotación:** con Aiven apagado, unas 25 peticiones anónimas cada 30 s ocupan todos los hilos. `liveness`, que usa Render, deja de responder y, tras 60 s, Render reinicia la instancia, lo que supone otro arranque en frío de 5 a 7 min. Con la base de datos funcionando, una ráfaga compite por el pool con las peticiones autenticadas. Con 0,1 CPU, cualquier ruta pública inundada ya degrada el servicio, así que la amplificación es moderada.

**Corrección:** aplicar a la base de datos el mismo patrón de caché que a Kafka:
```yaml
management.health.db.enabled: false   # y registrar un HealthIndicator "db" propio con caché de 30 s
```
Además, bajar `spring.datasource.hikari.connection-timeout` a unos 5 s en `demo`. Opcionalmente, quitar la sonda del monitor externo y usar `liveness` más una consulta autenticada a `readiness`.

### B-2 · Bajo · Sigue abierto el B-3 de T10: los secretos de desarrollo se activan si falta el perfil
**Dónde:** `application.yml:5-7,52,63-64`, `SecurityConfig.java:145-148`, `DemoProfileConfigTest.java:123-130`

**Descripción:** T10 lo pasó a T21 («que ningún perfil distinto de `local`/`test` pueda arrancar con los secretos de desarrollo»). No he encontrado ningún control: no hay `@Profile`, `acceptsProfiles` ni `getActiveProfiles` en `backend/src`.

**Explotación:** en Render, alguien define `SPRING_PROFILES_ACTIVE=` (vacío) o `prod` y se olvida de `JWT_SECRET`. La API arranca con `dev-secret-…-32b`, que es público, y cualquiera puede firmar un token de ADMIN.

**Corrección:** mover los valores de desarrollo a `application-local.yml` y dejar el `application.yml` base sin valores por defecto. Como alternativa mínima, que el arranque falle con el secreto de desarrollo fuera de `local` o `test`:
```java
if (DEV_JWT_SECRET.equals(secret) && !env.acceptsProfiles(Profiles.of("local", "test", "default-dev"))) {
    throw new IllegalStateException("JWT_SECRET de desarrollo fuera de local/test");
}
```
Hay que hacer lo mismo con los dos hashes.

### B-3 · Bajo · El código de la aplicación es escribible por el usuario que la ejecuta
**Dónde:** `Dockerfile:24,26`

**Descripción:** `adduser -h /app` crea `/app` como propietario `app`, y `--chown=app:app` hace lo mismo con los jar.

**Explotación:** tras una ejecución remota de código, el atacante reemplaza clases en `lib/` o `app.jar`. Puede mantener el control dentro del contenedor durante su vida, que en Render es hasta el siguiente arranque.

**Corrección:**
```diff
-RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app -h /app app
+RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app -H -h /nonexistent app
 WORKDIR /app
-COPY --from=build --chown=app:app /app/extracted ./
+COPY --from=build /app/extracted ./
```
Tomcat escribe en `/tmp`, que sigue siendo escribible.

### B-4 · Bajo · La descarga de Maven en el build no verifica la suma de comprobación
**Dónde:** `backend/.mvn/wrapper/maven-wrapper.properties:1-3`, `Dockerfile:12`

**Descripción:** con `distributionType=only-script`, el wrapper descarga `apache-maven-3.10.0-bin.zip` por HTTPS sin `distributionSha256Sum`. Además, Maven solo avisa (no falla) si la suma de una dependencia no coincide.

**Explotación:** si el repositorio o un mirror se ven comprometidos, se distribuye un Maven alterado que se ejecuta durante el build de la imagen.

**Corrección:**
```diff
+distributionSha256Sum=<sha256 publicado del zip 3.10.0>
```
Y en el `Dockerfile`, `./mvnw -q -B --strict-checksums …`.

### B-5 · Bajo (sin verificar) · Un `KAFKA_KEY` mal formado podría escribir la clave en el log
**Dónde:** `application-demo.yml:24-27`, `README.md:152`

**Descripción:** Boot trata el valor como contenido PEM si reconoce las cabeceras `-----BEGIN`, y si no, como la ruta de un recurso. Si se pega un PEM sin los saltos de línea, puede que no se reconozca, y entonces la excepción sería del tipo `Error reading certificate or key from file '<valor>'`, con el contenido de la clave en el mensaje. No lo he comprobado contra el código de Boot 4.1. Con `base64:` y un carácter inválido, el mensaje del decodificador normalmente no incluye el valor.

**Explotación:** la clave privada del cliente Kafka queda en los logs de Render y en cualquier sitio al que se envíen.

**Corrección:**
- Usar siempre `base64:` (no PEM en línea) y documentar `base64 -i service.key | tr -d '\n'`.
- Hacer un ensayo local con un valor mal formado y mirar el log.
- Si se filtra, rotar el certificado de servicio en Aiven.

### B-6 · Bajo · El README pone contraseñas y tokens en la línea de comandos
**Dónde:** `README.md:97-99` (contraseña de admin en `-d` y token en `-H`) y `README.md:14,121` (`htpasswd -bnBC 10 "" 'tu_password'`)

**Descripción:** quedan en el historial del shell y son visibles en `ps` mientras se ejecutan.

**Corrección:**
- `htpasswd -nBC 10 ""`, que pide la contraseña de forma interactiva.
- Para el login: `read -rs PASS` y `curl … --data-binary @-` con un heredoc.
- Para el token: `curl -H @- <<<"Authorization: Bearer $TOKEN"`, con `curl` 7.55 o posterior.

### B-7 · Bajo · La corrección de M-3 que propone el README puede confiar en rangos públicos
**Dónde:** `README.md:150`, `application-demo.yml:41-43`

**Descripción:** si la IP que llega es de Cloudflare, el README dice que se ponga «su rango» en `REMOTE_IP_INTERNAL_PROXIES`. Los rangos públicos de una CDN incluyen tráfico que controlan sus clientes, por ejemplo las peticiones salientes de Cloudflare Workers. Si ese tráfico llega a Render con un `X-Forwarded-For` elegido por el atacante, Tomcat lo aceptaría.

**Explotación:** se rotan IP falsas para saltarse el límite por IP. El límite por usuario sigue frenando el ataque.

**Corrección:**
- Confiar solo en el salto de Render (privado) siempre que sea posible.
- Si hay CDN, preferir la cabecera que Render documente como autoritativa (`server.tomcat.remoteip.remote-ip-header`) a confiar en todos los rangos de Cloudflare.
- Añadir esa advertencia al README y al ADR 0008.

### Informativos
- **I-1:** la raíz `/actuator/health` puede incluir los nombres de los grupos (`liveness`, `readiness`) también sin autenticar. Es irrelevante, y no lo he comprobado en Boot 4.
- **I-2:** un ADMIN ve `diskSpace` (ruta y espacio libre) y probablemente `ssl` (sujeto, emisor y caducidad del certificado de Aiven). Es aceptable.
- **I-3:** huecos en los tests de salud y actuator:
  - El acceso anónimo a `/actuator/health/readiness/db` no está probado.
  - VIEWER no está probado en la raíz ni en `/actuator/health/kafka`.
  - `HealthEndpointsIT.java:79-80` solo comprueba «distinto de 200», sin mirar el código exacto ni el cuerpo.
  - Con Kafka caído, no se comprueba que el 503 anónimo no lleve `components` (`HealthEndpointsKafkaDownIT.java:34-38`).
  - Falta un test con el actuator real que compruebe 401 sin token y 404 con token de ADMIN en `/actuator/env` y `/actuator/heapdump`.
  - `DemoProfileConfigTest.java:238` es una aserción vacía.
- **I-4:** `applicationTaskExecutor` hereda la cola sin límite de Boot (`SseHeartbeatConfig.java:39-42`). Se puede fijar con `spring.task.execution.pool.queue-capacity`.
- **I-5:** en `wake-demo.sh:23`, usar `curl --proto '=https' -s … -- "$URL$1"` y rechazar URL que no empiecen por `https://`.
- **I-6:** el JRE de Alpine incluye shell y `busybox`. Una imagen distroless (`gcr.io/distroless/java21-debian12:nonroot`) reduciría lo que puede usar un atacante.
- **I-7:** no pude leer `.env.example` (permiso denegado). Que no contenga secretos reales y que incluya las variables nuevas (`KAFKA_CA`, `KAFKA_CERT`, `KAFKA_KEY`, `REMOTE_IP_INTERNAL_PROXIES`, `PORT` y las de T10) queda sin verificar.
- **I-8:** no hay ningún test que fije que `ssl.endpoint.identification.algorithm` no está vacío en los clientes Kafka. Se puede añadir a `KafkaSslBundleConfigTest` comprobando que ningún mapa contiene esa clave con valor `""`.

## 5. Lo que está bien (controles verificados)

- **Variables obligatorias de `demo`:** las 8 no tienen valor por defecto (`application-demo.yml:6-8,29,46-50`), con tests en `DemoProfileConfigTest.java:74-121`.
- **Kafka:** `SSL` fijado en `demo` (`:31`), truststore limitado a la CA de Aiven y bundle aplicado a todos los clientes (`KafkaSslBundleConfigTest.java:52-109`).
- **Detalles del indicador de Kafka:** cuando falla, solo publica el tipo de excepción (`KafkaHealthIndicator.java:63-66`).
- **Actuator:** solo se exponen `health` e `info` (`application.yml:70`). Los detalles de health solo los ve ADMIN (`:83-84`) y `anyRequest().authenticated()` es la última regla (`SecurityConfig.java:84`).
- **Proxies de confianza:** comportamiento probado sobre HTTP real en los dos escenarios (`RemoteIpTrustedProxyIT`, `RemoteIpUntrustedProxyIT`). Se toma la IP más a la derecha que no es de confianza.
- **Imagen:**
  - Usuario numérico no root.
  - Bases fijadas por digest y actualizadas por Dependabot.
  - Build multi-stage sin JDK en la imagen final.
  - `COPY` selectivos y `.dockerignore` que excluye secretos y certificados.
  - Arranque con perfil `demo` por defecto (`Dockerfile:33`).
- **Ficheros de secretos fuera de git:** `.gitignore:5-17` ignora `.env*` (salvo el ejemplo), `*.pem`, `*.key`, `*.cert` y `secrets/`.
- **Logs:** ningún mensaje propio imprime secretos (`SecurityConfig.java:141-147`, `LoginRateLimiter.java:76-77,98`).
- **`wake-demo.sh`:** sin `eval`, con argumentos entre comillas y plazo validado.
- **Sonda de Render:** usa `liveness`, que no depende de servicios externos (`README.md:130`, `application.yml:78-79`).

## 6. Lo que no se ha podido verificar sin desplegar

- La IP de origen del proxy de Render, si hay CDN y si `X-Forwarded-For` se añade o se sustituye. Se comprueba con `README.md:139-146`. HSTS en la respuesta real, con `:138`.
- El propietario y los permisos de los Secret Files en `/etc/secrets` (punto 5), y si Render los añade al contexto de build.
- Si los servicios gratuitos de Render reciben tráfico de la red privada.
- Si el `ca.pem` de Kafka sirve también para PostgreSQL (M-1).
- Los valores reales de las variables en Render: hashes que no sean los de desarrollo, `CORS_ORIGINS` y que `SPRING_PROFILES_ACTIVE` sea `demo`.
- Si Aiven rechaza PLAINTEXT en sus listeners de Kafka.
- La lista completa de commits de la rama (no tenía `git`), el contenido de `.env.example` (permiso denegado) y los CVE de Spring Boot 4.1.0 y springdoc 3.0.0 (no tenía acceso a la red).
- El comportamiento en ejecución: no ejecuté tests ni la imagen.

---

## 7. Decisiones (revisión posterior al informe)

Decisiones tomadas tras leer el informe. Cada hallazgo o grupo está en su propio commit, con sus tests; la rama es `feat/t21-despliegue-render`. Tras las correcciones: `./mvnw verify` con 388 unitarios y 48 de integración, y 7 de 7 en Playwright (tres ejecuciones seguidas).

### Corregido en T21

| Hallazgo | Decisión | Commit |
|---|---|---|
| M-1 | **Corregido.** `DB_URL` con `sslmode=verify-full&sslrootcert=/etc/secrets/ca.pem` en el perfil demo y el README, con la nota de comprobar en Aiven que la CA de PostgreSQL es la de Kafka (si no, un Secret File `pg-ca.pem`). | `bcc8168` |
| B-2 | **Corrección completa.** Los valores de desarrollo (secreto JWT, hashes, base de datos del compose, Kafka y CORS de localhost) solo existen en `application-local.yml`; el `application.yml` base no tiene ninguno. `./mvnw spring-boot:run` y los tests activan `local` por el `pom.xml`, así que la CI, el e2e y el desarrollo no cambian. Desde el IDE: `SPRING_PROFILES_ACTIVE=local`. Después, a petición del autor, `application-local.yml` se excluye del jar con `maven-jar-plugin` (`JarSinPerfilLocalIT` lo comprueba sobre el jar construido): ni la imagen ni `java -jar` pueden activar `local`. `ProfilesConfigTest`: sin perfil ni variables no se resuelve nada y la aplicación entera no arranca. El coste fue el previsto (sin sorpresas). | `6c75266` |
| B-1 | **Corregido.** Sonda `db` propia con caché de 30 s (`CachingHealthIndicator`) y `connection-timeout` de 5 s en demo. | `00e6589` |
| B-3 | **Corregido.** `-H` y `COPY` sin `--chown`: `/app` y el jar son de root y no escribibles por `app`. Comprobado en la imagen: arranca con 512 MB, Tomcat escribe en `/tmp`, sin errores de permisos. | `98a1fa4` |
| B-4 | **Corregido.** `distributionSha256Sum` del zip de Maven 3.10.0 (`1f6d9909…8bddaff`), cotejado con el `.sha512` oficial de Apache y el de Maven Central (que no publica `.sha256` para ese fichero); el wrapper se niega con una suma equivocada. `-C` (`--strict-checksums`) en el Dockerfile. | `f071724` |
| B-5 | **No reproducible.** Ensayo con cinco valores mal formados de `KAFKA_KEY`: la aplicación no arranca con un error genérico y el contenido de la clave no aparece en el log (ni fragmentos, ni cabeceras PEM, ni `base64:`, ni el nombre de la variable). Documentado; no hace falta restringir el PEM en variables. | `1144535` |
| B-6, B-7 | **Corregido.** README sin contraseñas ni tokens en la línea de comandos (`htpasswd -nBC`, `read -rs`, `curl` con stdin y `-H @-`; comprobado que el token no aparece en `ps`). Advertencia de no confiar en rangos públicos ni en una CDN entera en el README y el ADR 0008. | `b4b69d0` |
| I-3 | **Corregido.** Tests con la aplicación entera de las rutas de componente, VIEWER, los endpoints no expuestos y Kafka caído sin componentes; sin la aserción vacía. | `4dfe7a6` |
| I-5 | **Corregido.** `wake-demo.sh` solo con `https://`, `--proto '=https'`, `--proto-redir` y `--`. | `b65ec21` |
| I-8 | **Corregido.** Test de que ningún cliente Kafka desactiva la verificación del nombre del host. | `5c35660` |
| I-4, I-6 | **Aceptados** como límites conocidos en el ADR 0008. | `47d6dc9` |

### Sin acción
- **I-1, I-2:** los nombres de los grupos en la raíz de `/actuator/health` y los detalles de `diskSpace` y `ssl` para ADMIN son aceptables.

### Pendiente: `.env.example`
- **I-7 y las partes de M-1, B-2 y B-6 que tocan ese fichero.** Una regla de permisos impide leerlo y editarlo, así que no se ha podido ni verificar su contenido ni actualizarlo. Hay que aplicarlo a mano:
  - `DB_URL`: `jdbc:postgresql://<host-aiven>:<puerto>/defaultdb?sslmode=verify-full&sslrootcert=/etc/secrets/ca.pem`, con su comentario (verify-full verifica cadena y nombre del host con la CA de los Secret Files; comprobar en Aiven que la CA de PostgreSQL es la de Kafka; si no, `pg-ca.pem`).
  - Comentario inicial: sustituir «En local no hace falta nada: los valores por defecto de desarrollo funcionan con `docker compose up -d`» por «En local, el perfil `local` (que activan `./mvnw spring-boot:run` y los tests; con `java -jar` o el IDE, `SPRING_PROFILES_ACTIVE=local`) trae los valores de desarrollo. Sin ese perfil ni estas variables, la aplicación no arranca».
  - Comentario de los hashes: `htpasswd -nBC 10 "" | tr -d ':\n'` (pide la contraseña sin ponerla en la línea de comandos).
  - Comprobar que no contiene ningún secreto real y que incluye `KAFKA_CA`, `KAFKA_CERT`, `KAFKA_KEY`, `REMOTE_IP_INTERNAL_PROXIES` y las variables de T10.

### Notas
- Durante la verificación apareció un fallo intermitente de `stream-tabs` en la suite completa (comparte el usuario `viewer` con `alerts-live` y el tope de 3 streams por usuario): los specs pasan ahora a correr en serie.
- Un ensayo del perfil demo hay que hacerlo con `-Dspring-boot.run.profiles=demo`: el `pom.xml` fija `local` en `spring-boot:run` y manda sobre `SPRING_PROFILES_ACTIVE`.
- Sigue sin poder verificarse hasta desplegar lo de la sección 6 (IP del cliente, permisos de `/etc/secrets`, red privada, CA de PostgreSQL), con los pasos del README.

