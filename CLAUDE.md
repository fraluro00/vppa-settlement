# PPA Settlement

Prueba técnica para Axpo Iberia. App full stack con dos partes:
1. **Monitor del precio de la luz**: descarga a diario el precio del mercado de REE, lo muestra en gráficas y avisa cuando supera el umbral de un usuario.
2. **Liquidador de PPAs**: gestiona contratos PPA y calcula su liquidación con `L = Σ (P_fijo − P_spot,h) × E_h`.

## Stack
- `backend/`: Java 21, Spring Boot 4, Spring Kafka, Spring Security (JWT HS256), JPA + Flyway, PostgreSQL.
- `frontend/`: Angular 22 (standalone, signals, zoneless), tests con Vitest.
- `e2e/`: Playwright.
- Infra local: `docker-compose.yml` (PostgreSQL, Kafka KRaft, Kafka UI).
- Demo: Angular en Vercel, backend en Render (Docker), Kafka y PostgreSQL en Aiven (plan gratuito).

## Comandos
- Infra: `docker compose up -d` (Kafka UI en http://localhost:8090)
- Backend: `cd backend && ./mvnw spring-boot:run` · tests unitarios: `./mvnw test` · todos los tests (incluidos IT): `./mvnw verify`
- Frontend: `cd frontend && npm start` · tests: `npm test`
- E2E: `cd e2e && npx playwright test`

## Arquitectura
Monolito modular. Módulos en `backend/src/main/java/com/fran/ppa/`: `contracts`, `prices`, `settlement`, `notifications`, `shared`.
Cada módulo es hexagonal: `domain` (Java puro, sin Spring), `application` (casos de uso), `infrastructure` (REST, JPA, Kafka).
**Los módulos no se llaman entre sí: se comunican solo por eventos de Kafka.**

Topics (máximo 5 por el plan gratuito de Aiven, máximo 2 particiones):
`market.prices.ingested`, `contracts.events`, `settlement.calculated`, `events.dlt`.

## Backlog
El backlog vive en GitHub Issues (épicas, sprints como milestones y tablero en GitHub Projects).
- Antes de empezar una tarea, léela con `gh issue view <n>` y sigue sus criterios de aceptación.
- Rama: `feat/t<n>-<descripcion-corta>`. El PR lleva `Closes #<n>`.
- No crees, edites ni cierres issues: eso lo hago yo.
- Commits y PRs sin firmas de IA: nada de `Co-Authored-By` ni «Generated with Claude Code».

## Reglas, skills y agentes
- Reglas en `.claude/rules/`: se cargan solas. `pr.md` siempre; `backend-style`, `api-conventions` y `kafka-conventions` al tocar `backend/`; `frontend-style` al tocar `frontend/` o `e2e/`.
- Skills que lanzo yo: `/revisar-cambios`, `/nuevo-evento <Evento> <topic> <productor> <consumidor>`, `/desplegar-demo`.
- Skill automática: `testing-patterns` (úsala siempre que escribas tests).
- Skills de diseño (terceros, solo frontend): `impeccable` para la UI del panel, las de Emil Kowalski (`emil-design-eng`, `animate`, `review-animations`, `improve-animations`, `animation-performance`, `break-ui`) para movimiento y pulido, y `design-taste-frontend` solo si se hace una landing. El panel es una herramienta interna de datos: nada de fotos de stock, shaders ni efectos de marketing.
- Subagentes: `code-reviewer` (Sonnet) al terminar cada funcionalidad, `security-auditor` (Opus) antes de desplegar y `debugger` (Opus) cuando un test o el build falle dos veces seguidas. No los lances por cada cambio pequeño.

## No hagas
- No metas lógica de negocio en controladores ni en consumidores de Kafka.
- No añadas topics nuevos sin actualizar `Topics.java`, `KafkaTopicsConfig.java` y este archivo.
- No escribas secretos en el código: todo va en variables de entorno (`.env.example`).
- No cambies el esquema sin una migración Flyway nueva (`V<n>__descripcion.sql`).
