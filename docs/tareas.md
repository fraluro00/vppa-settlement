# Tareas · Días 3–5 · Núcleo del backend

> **El backlog vivo está en GitHub Issues** (épicas, sprints y tablero), creado con `scripts/github/crear-backlog.sh`. Este archivo queda como referencia del detalle de cada tarea.


Objetivo del bloque: el backend ya ingiere precios, gestiona contratos y alertas, calcula liquidaciones y tiene login con JWT. **Sin Kafka todavía** (llega en los días 6–7): los módulos publican a través de una interfaz (puerto) y de momento se usa una implementación en memoria.

**Cómo trabajar cada tarea en Claude Code**
1. `Implementa la tarea T<n> de docs/tareas.md. Enséñame el plan antes de escribir código.`
2. Revisa el plan y da el OK.
3. `./mvnw test` en verde y `/revisar-cambios` sin hallazgos críticos.
4. Commit con el mensaje indicado y marca la casilla.

Al terminar T9, lanza el subagente `code-reviewer` sobre todo el bloque.

---

## Precios

- [ ] **T1 · Persistencia de precios**
  - Entidad JPA `HourlyPriceEntity` y repositorio en `prices/infrastructure`, mapeados a `HourlyPrice` del dominio.
  - Guardado idempotente: si la hora ya existe, se actualiza el precio (upsert).
  - Tests: `@DataJpaTest` del upsert (guardar dos veces la misma hora deja una fila).
  - Commit: `feat(prices): persistencia de precios horarios`

- [ ] **T2 · Cliente de REE**
  - `ReeClient.fetchDayAheadPrices(LocalDate)`: llama a `mercados/precios-mercados-tiempo-real` y devuelve los precios del día en hora de Madrid.
  - Guarda una respuesta real en `src/test/resources/ree/precios-ejemplo.json`.
  - Errores de REE (timeout, 5xx, JSON inesperado) → excepción propia `PriceSourceUnavailableException`.
  - Tests con `MockRestServiceServer` (sin dependencias nuevas): mapeo correcto, día con cambio de hora (23 o 25 horas) y error de REE.
  - Commit: `feat(prices): cliente de la REData API de REE`

- [ ] **T3 · Caso de uso de ingesta**
  - `IngestDailyPricesUseCase` en `prices/application`: descarga → guarda → publica `PriceIngested` vía el puerto `PriceEventPublisher`.
  - Implementación temporal del puerto que solo escribe en el log (se cambia por Kafka en los días 6–7).
  - `PriceIngestionJob` llama al caso de uso; si REE falla, reintenta 3 veces y deja log de error sin tumbar la app.
  - Tests unitarios del caso de uso con dobles de prueba.
  - Commit: `feat(prices): ingesta diaria con puerto de eventos`

- [ ] **T4 · API de precios**
  - `GET /api/v1/prices?from=&to=` para la gráfica (máximo 31 días por petición, si no → 400).
  - `POST /api/v1/prices/ingest?date=` para lanzar la ingesta a mano en la demo (solo rol `ADMIN` cuando exista T9).
  - Documentado en Swagger. Tests con `@WebMvcTest`.
  - Commit: `feat(prices): endpoints de consulta e ingesta manual`

## Contratos

- [ ] **T5 · CRUD de contratos PPA**
  - Entidad JPA, repositorio y casos de uso: crear, listar, consultar y actualizar.
  - `POST/GET/PUT /api/v1/contracts` con DTOs `record` validados.
  - `@RestControllerAdvice` común que devuelve `ProblemDetail` (400, 404, 409) para toda la API.
  - Publica `ContractCreated` / `ContractUpdated` vía puerto `ContractEventPublisher` (implementación de log).
  - Tests: validaciones del dominio, `@WebMvcTest` del controlador y del manejo de errores.
  - Commit: `feat(contracts): CRUD de contratos PPA`

## Alertas

- [ ] **T6 · Alertas de precio**
  - Dominio: `PriceAlert` y `AlertEvaluator` (Java puro) que decide qué alertas salta un precio (`ABOVE` / `BELOW`).
  - Entidad JPA sobre la tabla `price_alert` y `POST/GET/DELETE /api/v1/alerts`.
  - Tests unitarios del evaluador: igual al umbral, por encima, por debajo, alerta inactiva.
  - Commit: `feat(alerts): alertas de precio por umbral`

## Liquidación

- [ ] **T7 · Producción sintética**
  - `ProductionProfileGenerator` en `settlement/domain`: energía horaria (MWh) a partir de la potencia del contrato. Solar = curva de día con cero de noche; eólica = valor pseudoaleatorio con semilla fija para que sea reproducible.
  - Tests: solar da 0 de noche, nunca supera la potencia, misma semilla = mismo resultado.
  - Commit: `feat(settlement): perfil de producción sintético`

- [ ] **T8 · Caso de uso de liquidación mensual**
  - `SettleContractUseCase`: precios del mes + producción sintética + `SettlementCalculator` → guarda en `settlement` con upsert por `(contract_id, period)`.
  - Publica `SettlementCalculated` vía puerto `SettlementEventPublisher` (implementación de log).
  - `GET /api/v1/settlements?contractId=` y `POST /api/v1/settlements/run?period=YYYY-MM` para la demo.
  - Tests: unitario del caso de uso e idempotencia (ejecutar dos veces el mismo mes deja una fila).
  - Commit: `feat(settlement): liquidación mensual de contratos`

## Seguridad

- [ ] **T9 · Login con JWT y roles**
  - `POST /api/v1/auth/login` → JWT HS256 de 1 hora con el rol en un claim.
  - Dos usuarios en memoria con contraseña BCrypt desde variables de entorno: `admin` (ADMIN) y `viewer` (VIEWER).
  - Quitar el `permitAll()` temporal de `SecurityConfig`. ADMIN escribe; VIEWER solo lee. El stream SSE requiere token.
  - Tests: login correcto e incorrecto, 401 sin token, 403 de VIEWER al escribir.
  - Lanzar el subagente `security-auditor` antes del commit.
  - Commit: `feat(security): login con JWT y roles`

---

**Hecho cuando:** las 9 casillas están marcadas, `./mvnw test` está en verde, la CI pasa y desde Swagger puedes: hacer login, ingerir un día de precios, crear un contrato y una alerta, y liquidar un mes.
