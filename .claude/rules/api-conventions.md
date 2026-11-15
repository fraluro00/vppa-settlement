---
paths:
  - "backend/**"
---

# Convenciones de la API REST

- Prefijo `/api/v1/`. Recursos en plural: `/contracts`, `/prices`, `/alerts`, `/settlements`.
- Entrada y salida con DTOs `record` validados con Jakarta Validation (`@Valid`, `@NotNull`, `@Positive`).
- Errores con `ProblemDetail` (RFC 9457) desde un `@RestControllerAdvice` común.
- Códigos: `201` + cabecera `Location` al crear, `204` al borrar, `400` validación, `404` no existe, `409` conflicto.
- Paginación con `page` y `size` en listados que puedan crecer (precios, liquidaciones).
- Todo endpoint queda documentado en Swagger (`/swagger-ui.html`) con `@Operation`.
- Endpoints públicos: solo `/api/v1/auth/**`, `/actuator/health` y Swagger. El resto exige JWT.
