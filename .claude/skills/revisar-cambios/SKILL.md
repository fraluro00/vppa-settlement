---
name: revisar-cambios
description: Revisa los cambios pendientes frente a las reglas del proyecto
allowed-tools: Bash(git diff:*), Bash(git status), Read, Grep, Glob
disable-model-invocation: true
---

Revisa el diff actual (`git diff` y `git diff --staged`) frente a:
- `.claude/rules/backend-style.md` y `.claude/rules/frontend-style.md`
- `.claude/rules/api-conventions.md`
- `.claude/rules/kafka-conventions.md`

Devuelve una lista de hallazgos agrupada por gravedad (crítico, mejora, detalle), cada uno con archivo, línea y propuesta concreta.
Comprueba especialmente: dominio sin Spring, consumidores idempotentes, dinero en `BigDecimal`, tests para la lógica nueva.
Si no hay cambios pendientes (todo está ya en commits de la rama), revisa en su lugar `git diff main...HEAD`.

Comprueba también, si el diff toca perfiles, `application*.yml`, `pom.xml` o el `Dockerfile` (B-2 de la auditoría de T21):
- ¿El perfil `local` lo activan solo el plugin de Spring Boot (`spring-boot.run.profiles` del `pom.xml`) y Surefire/Failsafe? ¿Algún fichero que vaya dentro del jar (`application*.yml`, `META-INF`, el manifiesto) fija `spring.profiles.active`, `.default`, `.include` o `.group`, o usa `local` por defecto? Si el jar llevara `local` activado, volveríamos al secreto público en la nube.
- ¿Sigue el `application.yml` base sin valores de desarrollo (`dev-secret`, `$2y$10$`, `localhost`, `:ppa}`)? Esos valores solo deben estar en `application-local.yml`.
- ¿Sigue el `Dockerfile` fijando `SPRING_PROFILES_ACTIVE=demo`?
`ProfilesConfigTest` y `DemoProfileConfigTest` fijan estos puntos: comprueba que no se han debilitado.

No modifiques archivos.
