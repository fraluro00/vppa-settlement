---
paths:
  - "backend/**"
---

# Convenciones de la API REST

- Prefijo `/api/v1/`. Recursos en plural: `/contracts`, `/prices`, `/alerts`, `/settlements`.
- Entrada y salida con DTOs `record` validados con Jakarta Validation (`@Valid`, `@NotNull`, `@Positive`).
- Errores con `ProblemDetail` (RFC 9457) desde un `@RestControllerAdvice` común.
- Códigos: `201` + cabecera `Location` al crear, `204` al borrar, `400` validación, `404` no existe, `409` conflicto.
- Paginación con `page` y `size` en listados sin cota (contratos, alertas, liquidaciones). Los listados acotados por un rango validado (precios: máximo 31 días = 744 filas) no se paginan.
- Todo endpoint queda documentado en Swagger (`/swagger-ui.html`) con `@Operation`.
- Endpoints públicos: solo `/api/v1/auth/**`, `/actuator/health`, `/actuator/health/**` (liveness y readiness, solo el estado; los detalles solo para ADMIN, ADR 0008) y Swagger (si `SWAGGER_ENABLED`). El resto exige JWT.
- Acciones que no crean un recurso identificable (`POST /prices/ingest`, `POST /settlements/run`) responden `200` con el resultado de la operación, no `201`.
- Errores: las excepciones de cada módulo extienden las bases de `shared/error` (`InvalidRequestException` → 400, `ResourceNotFoundException` → 404, `ConflictException` → 409, `ExternalServiceUnavailableException` → 503, `TooManyRequestsException` → 429 con `Retry-After`). El `GlobalExceptionHandler` solo conoce esas bases, nunca clases de un módulo.
