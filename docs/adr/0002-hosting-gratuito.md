# ADR 0002 · Hosting gratuito para la demo

**Estado:** aceptada

## Decisión
- Frontend Angular en Vercel (sitio estático).
- Backend Spring Boot en Render (servicio web gratuito con Docker).
- Kafka y PostgreSQL en el plan gratuito de Aiven.

## Motivo
Vercel no ejecuta un backend Java siempre encendido escuchando Kafka. El PostgreSQL gratuito de Render caduca a los 30 días.

## Consecuencias
- El backend de Render se duerme tras 15 minutos sin tráfico y tarda alrededor de un minuto en despertar: abrir la app antes de la demo.
- Aiven gratuito: máximo 5 topics de 2 particiones y retención de hasta 3 días.
- JVM limitada con `-Xmx350m`.
