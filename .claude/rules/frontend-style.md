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
- Componentes con plantilla de más de ~20 líneas usan `.html` y `.scss` propios (`templateUrl`/`styleUrl`); inline solo para componentes mínimos.

## Diseño (skills de terceros instaladas)
- `impeccable` define y aplica el sistema de diseño: `frontend/DESIGN.md` + tokens en `styles.scss`. Toda pantalla nueva se maqueta con ella y respeta ese documento.
- `emil-design-eng` para el pulido de interacciones (hover, press, foco, toasts, popovers).
- `animate` antes de añadir movimiento; `review-animations` y `animation-performance` para revisarlo.
- `break-ui` sobre cada tabla y formulario con datos extremos antes de cerrar la tarea.
- Los fixtures de break-ui simulan todas las escrituras (POST, PUT, DELETE); nunca tocan la base de datos real.
- `design-taste-frontend` solo para una landing; el panel es una herramienta interna de datos: nada de fotos de stock, shaders ni efectos de marketing.
