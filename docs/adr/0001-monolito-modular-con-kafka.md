# ADR 0001 · Monolito modular comunicado por Kafka

**Estado:** aceptada

## Contexto
Dos semanas de desarrollo, un solo desarrollador y un hosting gratuito con 512 MB de RAM. Aun así, el dominio (precios, contratos, liquidaciones, alertas) es de eventos y se quiere demostrar arquitectura orientada a eventos.

## Decisión
Un único Spring Boot con cuatro módulos hexagonales (`contracts`, `prices`, `settlement`, `notifications`) que solo se comunican por topics de Kafka.

## Consecuencias
- Un solo despliegue, cabe en el plan gratuito de Render.
- Cada módulo puede extraerse a un microservicio sin cambiar contratos de eventos.
- Riesgo: perder eventos si la app cae entre guardar en BD y publicar. En producción se resolvería con *transactional outbox*.
