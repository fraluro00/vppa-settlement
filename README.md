# PPA Settlement · Prueba técnica Axpo

Monitor del precio de la luz con alertas y liquidador de contratos PPA. Spring Boot + Kafka + Angular.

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

## Despliegue de la demo
Ver `docs/adr/0002-hosting-gratuito.md` y la skill `/desplegar-demo` de Claude Code.
