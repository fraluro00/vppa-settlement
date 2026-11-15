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
No modifiques archivos.
