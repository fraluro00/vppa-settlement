---
paths:
  - "backend/**"
---

# Convenciones de Kafka

## Topics
Definidos en `shared/events/Topics.java` y creados en `shared/config/KafkaTopicsConfig.java`.
Límite del plan gratuito de Aiven: **5 topics, 2 particiones**. Hoy usamos 4.

| Topic | Evento | Clave |
| --- | --- | --- |
| `market.prices.ingested` | `PriceIngested` | fecha (`yyyy-MM-dd`) |
| `contracts.events` | `ContractCreated`, `ContractUpdated` | `contractId` |
| `settlement.calculated` | `SettlementCalculated` | `contractId` |
| `events.dlt` | mensaje original + error | la original |

## Eventos
- `record` inmutables en `shared/events`, serializados a JSON.
- Todo evento lleva `eventId` (UUID), `eventType`, `version` y `occurredAt`.
- Cambios incompatibles = nueva `version`; los consumidores toleran campos desconocidos.

## Consumidores
- **Idempotentes siempre**: un mismo evento procesado dos veces deja el mismo estado (upsert + clave única).
- Sin lógica de negocio en el `@KafkaListener`: delega en un caso de uso de `application`.
- `DefaultErrorHandler` con 3 reintentos y backoff; después, `DeadLetterPublishingRecoverer` a `events.dlt`.

## Tests
- Unitarios del caso de uso sin Kafka.
- Integración con Testcontainers (Kafka real), nunca con mocks del broker.
