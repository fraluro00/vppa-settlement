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

## Estructura
- `backend/` · Spring Boot, módulos `contracts`, `prices`, `settlement`, `notifications`.
- `frontend/` · Angular, una carpeta por funcionalidad en `src/app/features/`.
- `e2e/` · Playwright con page objects.
- `docs/adr/` · decisiones de arquitectura.
- `.claude/` · reglas, comandos, skill, agentes y hook para Claude Code (ver `CLAUDE.md`).

## Limitaciones conocidas
- El selector de contratos de la pantalla de liquidaciones carga solo los 100 primeros (tope de página del backend); a partir de ahí, el resto no aparece.
- La columna «Alerta» del historial de avisos resuelve el umbral con las 100 primeras alertas propias; las demás se muestran como dirección + id corto.

## Despliegue de la demo
Ver `docs/adr/0002-hosting-gratuito.md` y la skill `/desplegar-demo` de Claude Code.
