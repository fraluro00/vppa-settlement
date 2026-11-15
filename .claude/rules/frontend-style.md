---
paths:
  - "frontend/**"
  - "e2e/**"
---

# Estilo de código · frontend (Angular 22)

- Componentes standalone con `ChangeDetectionStrategy.OnPush` y signals para el estado.
- Una carpeta por funcionalidad en `src/app/features/`, cargada en diferido desde `app.routes.ts`.
- Las llamadas HTTP van en servicios (`*.service.ts`), nunca en componentes.
- La URL del backend sale de `core/api/api.config.ts`; nunca URLs escritas a mano.
- Tests con Vitest y `TestBed`; elementos que use Playwright con `data-testid`.
- Formato con Prettier (lo aplica el hook automáticamente).
