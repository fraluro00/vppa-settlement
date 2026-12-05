# ADR 0008 · Despliegue de la demo en Render y Aiven (T21)

**Estado:** aceptada. Completa el [ADR 0002](0002-hosting-gratuito.md) (qué hosting) con cómo se despliega.

## Contexto
El backend corre en el plan gratuito de Render (0,1 CPU, 512 MB, se duerme a los 15 min) contra PostgreSQL y Kafka gratuitos de Aiven (Kafka con TLS y certificado de cliente; ambos se apagan sin actividad).

## Decisiones

### La imagen de Docker
- Multi-stage con `./mvnw` (el mismo Maven que en desarrollo y en la CI), JRE Alpine, imágenes base fijadas por digest (Dependabot las actualiza) y un usuario sin privilegios (uid 10001). `.dockerignore` deja fuera tests, secretos y certificados.
- **Jar extraído** (`jarmode=tools`): arranca más rápido que el jar anidado.
- `-Xmx350m`, SerialGC, solo C1, metaspace y pilas acotados y `ExitOnOutOfMemoryError`: con 512 MB, si se agotara la memoria es mejor que el proceso muera y Render lo reinicie.
- **Arranque en frío medido con 0,1 CPU y 512 MB** (cuota de CPU de Docker en un Mac, así que Render puede variar): el jar extraído arranca en unos 300 s hasta `/actuator/health` frente a 449 s con el jar anidado. Es CPU pura (unos 35 s de CPU, con Hibernate y Spring Data a la cabeza), así que hay que contar **entre 5 y 7 minutos** al despertar la instancia. Las mediciones completas y lo que se probó y se descartó están en «Alternativas descartadas».

### El perfil `demo`
- Sin valores por defecto para secretos ni credenciales (JWT, hashes, base de datos, certificados): si falta una variable, la aplicación no arranca. Los únicos defaults son rutas de ficheros, `PORT` y los proxies de confianza. `DemoProfileConfigTest` lo vigila.
- `ddl-auto: none`: el esquema lo crea Flyway; en desarrollo y en los tests sigue en `validate`.
- **Kafka con un bundle PEM** (`ca.pem`, `service.cert`, `service.key`), sin convertirlos a JKS/PKCS12: no hacen falta `keytool` ni contraseñas y se leen como Secret Files de texto. Si el fichero no fuera legible, las variables `KAFKA_CA`, `KAFKA_CERT` y `KAFKA_KEY` admiten el contenido como `base64:…`. Se probó contra un Kafka con TLS y certificado de cliente obligatorio, con la clave en PKCS#8 y PKCS#1 y con el contenido en base64. Si falta un fichero, la aplicación no arranca y dice cuál. Si un valor `base64:` o PEM llega mal formado (sin saltos de línea, con `\n` literales, truncado, con caracteres inválidos o con el PEM corrupto), tampoco arranca, con un error genérico, y el contenido de la clave no aparece en el log: se ensayó caso por caso buscando fragmentos del cuerpo de la clave, las cabeceras PEM, el prefijo `base64:` y el nombre de la variable (hallazgo B-5 de la auditoría de T21, no reproducible).
- **El bundle SSL debe llegar a todos los clientes Kafka**: ver «El fallo TLS de los clientes Kafka y cómo se detectó».
- Pool de Hikari de 5 (Aiven gratuito: 20 conexiones, 3 reservadas) y 25 hilos de Tomcat.

### Perfiles: los valores de desarrollo solo existen en `local` (B-3 de T10)
El `application.yml` base no tiene ningún valor de desarrollo: la base de datos, Kafka, CORS, el secreto JWT y los hashes de las contraseñas son obligatorios y llegan por variables de entorno (perfil `demo`) o por `application-local.yml` (perfil `local`), donde están el secreto JWT público, los hashes de `admin`/`admin` y `viewer`/`viewer`, la base de datos del compose y los orígenes de localhost. Sin ninguno de los dos perfiles, y sin variables, la aplicación no arranca, así que una configuración incompleta en la nube (un `SPRING_PROFILES_ACTIVE` vacío o equivocado) ya no puede acabar con el secreto público en uso. Antes, solo había un aviso en el log.
- `./mvnw spring-boot:run` activa `local` por la propiedad `spring-boot.run.profiles` del `pom.xml` (se cambia con `-Dspring-boot.run.profiles=demo`), y Surefire y Failsafe lo activan para los tests. Desde el IDE hay que poner `SPRING_PROFILES_ACTIVE=local`. La imagen de Docker fija `demo`.
- Los valores no secretos con sentido en todos los entornos (caducidad del token, límite de intentos, Swagger) conservan su valor por defecto en el base.
- `application-local.yml` **no va dentro del jar**: `maven-jar-plugin` lo excluye y solo queda en `target/classes`, de donde lo leen `spring-boot:run`, el IDE y los tests. Así, ni la imagen ni ningún `java -jar` pueden activar `local`, aunque alguien ponga `SPRING_PROFILES_ACTIVE=local` en la nube (no hay nada que cargar y la aplicación no arranca). Consecuencia: `java -jar` con `local` ya no funciona. `JarSinPerfilLocalIT` lo comprueba sobre el jar construido (sin el fichero, sin valores de desarrollo, sin perfiles activados). `ProfilesConfigTest` fija que el base no contiene ningún valor de desarrollo, que sin perfil no se resuelve ninguna propiedad obligatoria, que la aplicación entera no arranca y que los hashes de desarrollo son los de `admin` y `viewer`.

### Sondas de salud
- **`/actuator/health/liveness`** («el proceso funciona»): no depende de nada externo. Es lo que usa Render, que reinicia una instancia que falla 60 s seguidos: una caída de Kafka o de la base de datos no debe reiniciar nada.
- **`/actuator/health/readiness`** («puede atender»): incluye la base de datos y Kafka. Es pública y devuelve solo el estado; los componentes y sus detalles, solo con un token de ADMIN. `KafkaHealthIndicator` usa un único cliente, plazo de 3 s y resultado cacheado 30 s.
- Las dos son públicas (`/actuator/health/**`); el resto de `/actuator` exige token.

### IP del cliente y HSTS (M-3 de la auditoría de T10)
- Con `server.forward-headers-strategy=native`, Tomcat toma la IP y el esquema de `X-Forwarded-For` y `X-Forwarded-Proto` solo si el salto anterior es un proxy de confianza, y elige la IP más a la derecha que no lo es. Los proxies de confianza son por defecto los de Tomcat (rangos privados y loopback), explícitos en el perfil y cambiables con `REMOTE_IP_INTERNAL_PROXIES` sin reconstruir la imagen.
- **Advertencia: confiar solo en el salto de Render, nunca en rangos públicos.** Si la verificación de M-3 mostrara que la IP que llega no está en la lista, se añade exactamente ese salto (su IP o su rango privado), no un rango público ni una CDN entera: los de una CDN como Cloudflare incluyen tráfico que controlan sus clientes (Workers y similares), y si llega con un `X-Forwarded-For` elegido por quien ataca, Tomcat lo aceptaría y se podría rotar IP falsas para saltarse el límite por IP (el límite por usuario seguiría frenando). Tampoco `0.0.0.0/0` ni `.*`. Si hubiera una CDN delante, lo correcto es usar la cabecera que Render documente como autoritativa (`server.tomcat.remoteip.remote-ip-header`) en vez de ampliar los proxies de confianza.
- Dos tests con la aplicación entera sobre HTTP fijan el comportamiento: con un proxy de confianza cada IP cuenta aparte, un `X-Forwarded-For` falso no evita el límite y la respuesta lleva HSTS; con uno que no lo es, todos comparten contador y no hay HSTS (el síntoma a vigilar en Render).
- Cómo funciona Render por dentro (qué IP ve la aplicación, si el contenedor lee los Secret Files siendo no root) no está documentado: se comprueba en el primer despliegue (README, «Despliegue en Render»).

### Apagados y arranque en frío
Render duerme el servicio a los 15 min y Aiven apaga los servicios gratuitos sin actividad continua. La rutina (README, «Rutina de la demo») es encender Aiven, despertar Render con `scripts/wake-demo.sh` (espera hasta 8 min) y comprobar; la semana de la defensa, un monitor externo mantiene la instancia despierta.

### El fallo TLS de los clientes Kafka y cómo se detectó
En Boot 4 el bundle SSL (`spring.kafka.ssl.bundle`) no está en las propiedades que devuelve `KafkaProperties.buildXProperties()`: lo aplica `KafkaAutoConfiguration` a cada cliente a partir de `KafkaConnectionDetails` (servidores, protocolo de seguridad y bundle). La aplicación construía a mano su `KafkaAdmin` y las factorías de productor, consumidores y DLT (para sus serializadores propios) y solo copiaba los servidores, así que esos clientes se conectaban **sin TLS ni truststore**. Contra Aiven habría fallado el handshake en todos, y el administrador, que ni siquiera lo dice (`spring.kafka.admin.fail-fast` es `false` por defecto), habría dejado la aplicación arrancada sin topics.

**Cómo se detectó.** Ningún test de CI lo cubría (los Testcontainers usan Kafka sin TLS) ni lo habría delatado `/actuator/health`. Se detectó ejecutando la aplicación con el perfil `demo` contra un broker `apache/kafka` local con TLS y certificado de cliente obligatorio (una CA creada con `openssl`, como hace Aiven): los tres consumidores registraban `SslAuthenticationException: SSL handshake failed … PKIX path building failed`.

**Arreglo.** Se elimina el `KafkaAdmin` propio (el de Boot ya aplica el bundle) y `KafkaClientSettings` aplica a productor, consumidores y plantilla del DLT lo mismo que Boot, con la API pública (`SslBundleSslEngineFactory`). Tras el arreglo: arranque limpio, 4 topics creados por TLS, 3 grupos de consumo y un flujo completo de ingesta y aviso. Un test comprueba, sin broker y con la configuración real de los beans, que administrador, productor, DLT y los dos consumidores llevan el bundle (sin el arreglo fallan 4 tests).

## Alternativas descartadas

**Arranque en frío medido** (0,1 CPU y 512 MB, segundos hasta `/actuator/health`; el tiempo de pared con esa cuota varía ±30 % entre ejecuciones idénticas, así que solo la diferencia del jar extraído es creíble):

| Variante | Mediciones (s) |
|---|---|
| Jar anidado | 449 (una) |
| **Jar extraído (el elegido)** | 298, 330 y 283 |
| Jar extraído + AOT | 215 y 301 |
| Jar extraído + AOT + `ddl-auto: none` + JMX off | 293 y 313 |
| Jar extraído + `ddl-auto: none` + JMX off | 367 y 258 |

- **AOT de Spring en la JVM (`process-aot` y `spring.aot.enabled=true`): descartado.** Los rangos de las mediciones con y sin AOT se solapan: no hay mejora medible. Y tiene un coste funcional probado: AOT congela en el build las condiciones sobre propiedades, y springdoc se activa con una condición sobre `springdoc.api-docs.enabled`. Con AOT, `SWAGGER_ENABLED=false` seguía sirviendo `/v3/api-docs` y la interfaz (200) mientras que sin AOT devuelve 404, así que el interruptor del ADR 0007 dejaba de funcionar. Mantenerlo exigiría reescribirlo como mecanismo en tiempo de ejecución a cambio de nada medible.
- **`ddl-auto: none` y `spring.jmx.enabled=false`: sin beneficio medible.** Se mantienen por otras razones: en el perfil demo el esquema lo crea Flyway y no tiene sentido que Hibernate lo valide al arrancar (los tests y el desarrollo siguen en `validate`), y JMX ya estaba desactivado por defecto en Boot, pero queda explícito.
- **Inicialización perezosa (`spring.main.lazy-initialization`): descartada.** Podría dejar sin arrancar a los consumidores Kafka hasta su primer uso. El arranque diferido de JPA (`bootstrap-mode=deferred`) no arrancaba porque faltaba `applicationTaskExecutor`; eso se corrigió aparte, pero no se adopta porque lo que cuenta es el tiempo hasta poder atender y la CPU de arranque es la misma.
- **Flags de la JVM de diagnóstico** (`-XX:-BytecodeVerificationRemote`): no son soportados y exigen desbloquearlos; no compensa.
- **JKS/PKCS12 en vez de PEM para Kafka:** exige convertir los ficheros de Aiven con `keytool` y `openssl`, tres contraseñas, y los ficheros son binarios (los Secret Files de Render son de texto). Se mantiene el PEM.
- **Comprobación de Render en `readiness`:** una caída de Kafka o de la base de datos sacaría el servicio de rotación y, tras 60 s, lo reiniciaría sin que eso arregle nada. Render usa `liveness`.

## Límites conocidos
Detectados en la auditoría de T21 (`docs/reviews/seguridad-T21.md`) y aceptados:
- **Cola sin límite en `applicationTaskExecutor` (I-4).** El ejecutor por defecto hereda de Boot una cola de tareas sin tope (`spring.task.execution.pool.queue-capacity`). Se acepta porque solo lo usan el procesamiento asíncrono de MVC y el arranque diferido de JPA, que no reciben trabajo que se pueda provocar desde fuera en volumen (los streams SSE no pasan por él: los sirve el propio emisor, y el cierre de los expulsados va al pool del latido, acotado a 4 hilos). Si algún día recibiera tareas de usuario, habría que acotarla.
- **JRE de Alpine, con shell y `busybox`, en lugar de una imagen sin shell (I-6).** Una imagen distroless dejaría menos herramientas a quien consiguiera ejecutar código en el contenedor, pero complica depurar en una demo (no hay `docker exec` útil) y exige otra cadena de imágenes que mantener. Se acepta porque el riesgo ya está acotado por otras capas: usuario no root sin directorio personal, código de `/app` de root y no escribible, ningún secreto ni certificado dentro de la imagen y bases fijadas por digest.

## Consecuencias
- Un despertar de Render son 5 a 7 minutos: no hay nada que ganar optimizando más sin cambiar de plan.
- La imagen no se puede probar contra Aiven antes de desplegar; lo que sí se probó en local (TLS con certificado de cliente, proxies, perfil) cubre las partes que fallan en silencio.
