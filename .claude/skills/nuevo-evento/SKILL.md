---
name: nuevo-evento
description: Crea un evento de Kafka completo (record, productor, consumidor y tests)
argument-hint: <NombreEvento> <topic> <modulo-productor> <modulo-consumidor>
disable-model-invocation: true
---

Crea el evento `$ARGUMENTS` siguiendo `.claude/rules/kafka-conventions.md`:

1. `record` del evento en `shared/events` con `eventId`, `eventType`, `version` y `occurredAt`.
2. Si el topic es nuevo: añádelo a `Topics.java`, `KafkaTopicsConfig.java` y `CLAUDE.md`. Avisa si supera el límite de 5 topics.
3. Productor en `infrastructure` del módulo productor, usando `KafkaTemplate` y la clave indicada en las reglas.
4. Consumidor en `infrastructure` del módulo consumidor que delega en un caso de uso de `application`.
5. Test unitario del caso de uso y test de integración del flujo con Testcontainers.

Al terminar, ejecuta `./mvnw test` y resume qué has creado.
