---
name: testing-patterns
description: Cómo escribir tests en este repo (JUnit 5 + AssertJ, Testcontainers, Vitest y Playwright). Úsala al crear o modificar tests.
---

# Patrones de testing

## Backend
- **Unitarios** (`src/test/java/.../domain`, `.../application`): JUnit 5 + AssertJ, sin Spring. Ejemplo de referencia: `SettlementCalculatorTest`.
  - Un comportamiento por test, nombre en español que lo describe.
  - Casos frontera obligatorios en liquidación: precio negativo, energía 0, mercado por encima y por debajo del fijo.
- **Integración**: `@SpringBootTest` + Testcontainers (`postgres`, `kafka`) con `@ServiceConnection`.
  - Verifica el flujo completo: publicar evento → consumir → estado en BD.
  - Usa Awaitility para esperar el consumo asíncrono, nunca `Thread.sleep`.
- **Cliente REE**: WireMock con respuestas JSON reales guardadas en `src/test/resources/ree/`.

## Frontend
- Vitest con `TestBed`. Servicios HTTP con `provideHttpClientTesting()` y `HttpTestingController`.
- Componentes: comprobar lo que ve el usuario (texto, estados vacíos, errores), no detalles internos.

## E2E (Playwright)
- Page objects en `e2e/pages/`. Selectores por rol o `data-testid`, nunca por clases CSS.
- Un test por flujo de la demo: login, gráfica de precios, crear alerta, alta de contrato, ver liquidación, aviso en vivo.
