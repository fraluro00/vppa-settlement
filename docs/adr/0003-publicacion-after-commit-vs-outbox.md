# ADR 0003 · Publicación de eventos Kafka tras commit vs. transactional outbox

**Estado:** aceptada

## Contexto

Los módulos `contracts`, `prices` y `settlement` persisten cambios en PostgreSQL y deben publicar eventos en Kafka para que otros módulos reaccionen (T13 alertas reactivas, T14 liquidación reactiva). El riesgo clásico es emitir el evento antes de que el commit confirme en BD: si la transacción hace rollback, el evento ya salió y los consumidores operan sobre datos inexistentes.

## Opciones consideradas

1. **`@TransactionalEventListener(AFTER_COMMIT)`** — el caso de uso publica un `ApplicationEvent` de Spring; un listener del mismo bean lo envía a Kafka tras el commit con fire-and-forget (`whenComplete`).

2. **Transactional outbox** — se persiste el evento en una tabla `outbox_event` dentro de la misma transacción de BD; un proceso relay (scheduler o Debezium CDC) la vacía hacia Kafka.

## Decisión

Opción 1: `@TransactionalEventListener(AFTER_COMMIT, fallbackExecution = true)`.

Razones:
- Implementación simple, sin tabla adicional ni proceso relay.
- `fallbackExecution = true` previene la pérdida silenciosa si el use case se llama fuera de transacción.
- Producción idempotente (`acks=all`, `enable.idempotence=true`) y sin headers de tipo en el payload (`setAddTypeInfo(false)`), compatible con consumidores de distintas versiones.

## Consecuencias

- **Ventana de pérdida**: si Kafka está caído en el instante justo posterior al commit de BD, el evento se pierde. Solo queda un `log.error` con `eventId` y topic para auditoría manual.
- **Sin at-least-once en caso de fallo de red post-commit**: el outbox lo garantizaría a costa de una tabla, un relay y latencia añadida.
- **Aceptable para esta demo**: monolito con un único nodo, Aiven plan gratuito sin HA. Para producción real se implementaría el outbox.
