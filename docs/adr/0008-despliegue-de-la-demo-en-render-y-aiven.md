# ADR 0008 · Despliegue de la demo en Render y Aiven (T21)

**Estado:** aceptada. Completa el [ADR 0002](0002-hosting-gratuito.md) (qué hosting) con cómo se despliega.

## Contexto
El backend corre en el plan gratuito de Render (0,1 CPU, 512 MB, se duerme a los 15 min) contra PostgreSQL y Kafka gratuitos de Aiven (Kafka con TLS y certificado de cliente; ambos se apagan sin actividad).

## Decisiones

### La imagen de Docker
- Multi-stage con `./mvnw` (el mismo Maven que en desarrollo y en la CI), JRE Alpine, imágenes base fijadas por digest (Dependabot las actualiza) y un usuario sin privilegios (uid 10001). `.dockerignore` deja fuera tests, secretos y certificados.
- **Jar extraído** (`jarmode=tools`): arranca más rápido que el jar anidado.
- `-Xmx350m`, SerialGC, solo C1, metaspace y pilas acotados y `ExitOnOutOfMemoryError`: con 512 MB, si se agotara la memoria es mejor que el proceso muera y Render lo reinicie.
- **Arranque en frío medido con 0,1 CPU y 512 MB** (cuota de CPU de Docker en un Mac, así que Render puede variar):

| Variante | Hasta `/actuator/health` |
|---|---|
| Jar anidado | 449 s (1 medición) |
| **Jar extraído (el elegido)** | 298, 330 y 283 s |
| Jar extraído + AOT | 215 y 301 s |
| Jar extraído + AOT + `ddl-auto: none` + JMX off | 293 y 313 s |
| Jar extraído + `ddl-auto: none` + JMX off | 367 y 258 s |

  El tiempo de pared con esa cuota varía ±30 % entre ejecuciones idénticas, así que solo la diferencia del jar extraído es creíble. Es CPU pura (unos 35 s de CPU de arranque, Hibernate y Spring Data a la cabeza): hay que contar **entre 5 y 7 minutos** al despertar la instancia.
- **AOT de Spring descartado.** No mejora de forma medible y, además, congela en el build las condiciones sobre propiedades: con AOT, `SWAGGER_ENABLED=false` dejaba de apagar Swagger (la condición de springdoc se evalúa al compilar). La inicialización perezosa también se descartó: podría dejar sin arrancar a los consumidores Kafka.

### El perfil `demo`
- Sin valores por defecto para secretos ni credenciales (JWT, hashes, base de datos, certificados): si falta una variable, la aplicación no arranca. Los únicos defaults son rutas de ficheros, `PORT` y los proxies de confianza. `DemoProfileConfigTest` lo vigila.
- `ddl-auto: none`: el esquema lo crea Flyway; en desarrollo y en los tests sigue en `validate`.
- **Kafka con un bundle PEM** (`ca.pem`, `service.cert`, `service.key`), sin convertirlos a JKS/PKCS12: no hacen falta `keytool` ni contraseñas y se leen como Secret Files de texto. Si el fichero no fuera legible, las variables `KAFKA_CA`, `KAFKA_CERT` y `KAFKA_KEY` admiten el contenido como `base64:…`. Se probó contra un Kafka con TLS y certificado de cliente obligatorio, con la clave en PKCS#8 y PKCS#1 y con el contenido en base64. Si falta un fichero, la aplicación no arranca y dice cuál.
- **Boot 4 aplica el bundle a través de `KafkaConnectionDetails`.** El `KafkaAdmin` propio y las factorías de productor y consumidores solo copiaban los servidores y se conectaban sin TLS. Ahora el administrador es el de Boot y `KafkaClientSettings` aplica a los demás lo mismo que Boot. Un test comprueba la configuración real de todos los clientes.
- Pool de Hikari de 5 (Aiven gratuito: 20 conexiones, 3 reservadas) y 25 hilos de Tomcat.

### Sondas de salud
- **`/actuator/health/liveness`** («el proceso funciona»): no depende de nada externo. Es lo que usa Render, que reinicia una instancia que falla 60 s seguidos: una caída de Kafka o de la base de datos no debe reiniciar nada.
- **`/actuator/health/readiness`** («puede atender»): incluye la base de datos y Kafka. Es pública y devuelve solo el estado; los componentes y sus detalles, solo con un token de ADMIN. `KafkaHealthIndicator` usa un único cliente, plazo de 3 s y resultado cacheado 30 s.
- Las dos son públicas (`/actuator/health/**`); el resto de `/actuator` exige token.

### IP del cliente y HSTS (M-3 de la auditoría de T10)
- Con `server.forward-headers-strategy=native`, Tomcat toma la IP y el esquema de `X-Forwarded-For` y `X-Forwarded-Proto` solo si el salto anterior es un proxy de confianza, y elige la IP más a la derecha que no lo es. Los proxies de confianza son por defecto los de Tomcat (rangos privados y loopback), explícitos en el perfil y cambiables con `REMOTE_IP_INTERNAL_PROXIES` sin reconstruir la imagen.
- Dos tests con la aplicación entera sobre HTTP fijan el comportamiento: con un proxy de confianza cada IP cuenta aparte, un `X-Forwarded-For` falso no evita el límite y la respuesta lleva HSTS; con uno que no lo es, todos comparten contador y no hay HSTS (el síntoma a vigilar en Render).
- Cómo funciona Render por dentro (qué IP ve la aplicación, si el contenedor lee los Secret Files siendo no root) no está documentado: se comprueba en el primer despliegue (README, «Despliegue en Render»).

### Apagados y arranque en frío
Render duerme el servicio a los 15 min y Aiven apaga los servicios gratuitos sin actividad continua. La rutina (README, «Rutina de la demo») es encender Aiven, despertar Render con `scripts/wake-demo.sh` (espera hasta 8 min) y comprobar; la semana de la defensa, un monitor externo mantiene la instancia despierta.

## Consecuencias
- Un despertar de Render son 5 a 7 minutos: no hay nada que ganar optimizando más sin cambiar de plan.
- La imagen no se puede probar contra Aiven antes de desplegar; lo que sí se probó en local (TLS con certificado de cliente, proxies, perfil) cubre las partes que fallan en silencio.
