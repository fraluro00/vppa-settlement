# Imagen del backend para Render (plan gratuito: 0,1 CPU y 512 MB de RAM).
# Las imágenes base van fijadas por digest (índice multi-arquitectura: amd64 en Render, arm64 en local) y
# Dependabot propone su actualización (ecosistema docker en .github/dependabot.yml).

# ── Compilación ──────────────────────────────────────────────────────────────
# Con ./mvnw se usa el mismo Maven que en desarrollo y en la CI (backend/.mvn/wrapper), no el de la imagen, y el
# wrapper comprueba la suma SHA-256 del zip de Maven (distributionSha256Sum). -C (--strict-checksums) hace que Maven
# falle, y no solo avise, si la suma de una dependencia o de un plugin no coincide con la que publica el repositorio.
FROM eclipse-temurin:21-jdk-alpine@sha256:c07bb82e004a166b5d3d63b84ad70e2e822f228505e2e0c0b8dfdc2890d22f13 AS build
WORKDIR /app
# Las dependencias en su propia capa: solo se descargan de nuevo si cambia el pom.
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -q -B -C dependency:go-offline
COPY src ./src
RUN ./mvnw -q -B -C -Dmaven.test.skip=true package
# Jar «extraído» (modo tools de Spring Boot): sus dependencias quedan sueltas en lib/ en vez de anidadas.
# En el plan gratuito arranca ~34 % más rápido (medido con 0,1 CPU y 512 MB: 298 s frente a 449 s hasta
# /actuator/health) porque no hay que abrir los jars anidados. Se renombra para no depender de la versión.
RUN java -Djarmode=tools -jar target/*.jar extract --destination /app/extracted \
    && mv /app/extracted/*.jar /app/extracted/app.jar

# ── Ejecución ────────────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70
# Usuario sin privilegios (uid numérico fijo): si la aplicación se viera comprometida, no sería root. Sin
# directorio personal (-H) y con el código en /app propiedad de root: el usuario de la aplicación solo puede leerlo, de
# modo que quien consiguiera ejecutar código no podría sustituir el jar ni las dependencias. Tomcat escribe en /tmp.
RUN addgroup -S -g 10001 app && adduser -S -H -u 10001 -G app -h /nonexistent app
WORKDIR /app
COPY --from=build /app/extracted ./
USER 10001:10001

# -Xmx350m deja ~160 MB para metaspace, hilos, buffers de Kafka y el propio SO dentro de los 512 MB.
# SerialGC y C1 solos (TieredStopAtLevel=1): con 0,1 CPU el arranque es lo que más pesa y el pico de
# rendimiento no importa en una demo. Si se agota la memoria, el proceso muere y Render lo reinicia.
ENV JAVA_TOOL_OPTIONS="-Xmx350m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MaxMetaspaceSize=128m -Xss512k -XX:+ExitOnOutOfMemoryError"
ENV SPRING_PROFILES_ACTIVE=demo
# Informativo: en Render la aplicación escucha en $PORT (10000 por defecto) y en local en 8080 (server.port).
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
