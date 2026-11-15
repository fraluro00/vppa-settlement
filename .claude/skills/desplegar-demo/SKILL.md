---
name: desplegar-demo
description: Checklist de despliegue de la demo (Vercel + Render + Aiven)
disable-model-invocation: true
---

Guíame por el despliegue de la demo, paso a paso, comprobando cada punto antes de pasar al siguiente:

1. Tests en verde: `cd backend && ./mvnw test` y `cd frontend && npm test`.
2. Aiven: Kafka y PostgreSQL en estado *Running*; certificados descargados (truststore y keystore).
3. Render: servicio web con `backend/Dockerfile`, variables de `.env.example` cargadas y certificados como *Secret Files*.
4. Vercel: proyecto con raíz `frontend/`; `environment.ts` apuntando a la URL de Render.
5. CORS: `CORS_ORIGINS` con el dominio de Vercel.
6. Humo: `/actuator/health` responde `UP`, el panel carga y llega un evento SSE.

No ejecutes despliegues por mí: dime los comandos o pasos y espera mi confirmación.
