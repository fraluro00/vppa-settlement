# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

Profesionales del mercado eléctrico en Axpo Iberia con dos perfiles de acceso: **ADMIN** (configuran alertas, gestionan contratos PPA, lanzan liquidaciones) y **VIEWER** (consultan precios, contratos y liquidaciones en modo lectura). Trabajan en pantallas de escritorio, sesiones largas con alta carga de información simultánea.

## Product Purpose

Herramienta interna de operaciones energéticas. Dos módulos: (1) monitor del precio del mercado eléctrico español (REE), con gráfica histórica y alertas por umbral de precio; (2) liquidador de PPAs, que gestiona contratos de compraventa de energía a precio fijo y calcula la liquidación mensual `L = Σ (P_fijo − P_spot,h) × E_h` para cada contrato. El éxito es que el equipo pueda supervisar exposición al mercado spot y cerrar liquidaciones mensuales sin exportar a hojas de cálculo.

## Positioning

Resuelve en un mismo flujo la vigilancia de precios de mercado y la liquidación contractual PPA, integrando ingesta automática (REE API), alertas reactivas (Kafka) y cálculo idempotente bajo el mismo modelo de datos. No es un cuadro de mando ejecutivo ni una herramienta de análisis histórico: es la consola de operaciones del día a día.

## Operating Context

- Sesiones de escritorio en entorno corporativo; sin uso móvil previsto.
- Los precios horarios llegan a diario de REE y se recalculan las liquidaciones de forma reactiva vía Kafka.
- Los contratos PPA tienen un horizonte de meses; las liquidaciones se consultan por período (mes/año).
- Los usuarios ya conocen la fórmula de liquidación PPA; no necesitan que se les explique en la interfaz.
- La herramienta se despliega como demo técnica para evaluación (Vercel + Render + Aiven); el criterio es paridad de comportamiento con un entorno real.

## Capabilities and Constraints

- Angular 22 (standalone, signals, zoneless, OnPush) + Spring Boot 4 + Kafka.
- Sin librería de componentes pesada; sin fotos de stock, shaders ni efectos de marketing.
- Dos roles: ADMIN y VIEWER; autenticación JWT HS256.
- Densidad de datos alta: tablas paginadas, gráficas de series temporales, formularios de contratos.
- Accesibilidad WCAG AA en controles interactivos.

## Brand Commitments

Ninguno formal. La aplicación se llama **PPA Settlement**. Tono funcional y directo; sin personaje, sin voz editorial. Los textos de interfaz están en español.

## Evidence on Hand

- Código fuente completo del backend (Spring Boot 4) y esqueleto del frontend (Angular 22).
- Endpoints documentados en Swagger (`/swagger-ui.html`).
- Sin logotipo, sin guía de marca, sin paleta corporativa establecida.

## Product Principles

1. **Densidad sin ruido**: cada píxel de interfaz es información operativa o ayuda a leerla.
2. **Coherencia de estado**: el sistema refleja en todo momento el estado real del mercado y los contratos, sin ambigüedad sobre qué está calculado y qué no.
3. **Confianza a primera vista**: un profesional del sector debe entender qué hace la herramienta y confiar en sus cifras antes de leer una sola línea de documentación.

## Accessibility & Inclusion

WCAG 2.1 AA. Controles de formulario con etiquetas, estados de foco visibles, mensajes de error asociados al campo. Regiones `aria-live` para notificaciones asíncronas (toasts, avisos SSE).
