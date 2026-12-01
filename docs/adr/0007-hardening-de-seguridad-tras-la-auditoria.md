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
