---
paths:
  - "backend/**"
---

# Estilo de código · backend (Java 21)

- Arquitectura hexagonal por módulo: `domain` → `application` → `infrastructure`. Las dependencias solo apuntan hacia `domain`.
- `domain` es Java puro: sin anotaciones de Spring ni de JPA. Las entidades JPA viven en `infrastructure` y se mapean a/desde el dominio.
- Puertos de salida (repositorios y publicadores de eventos) como interfaces Java puras en `application` del módulo. Sus implementaciones (adaptadores) van en `infrastructure`. No se mueven a `domain`.
- Inyección por constructor. Nunca `@Autowired` en campos.
- DTOs, eventos y value objects como `record`.
- Importes con `BigDecimal` y redondeo `HALF_EVEN` a 2 decimales. Nunca `double` para dinero o precios.
- Fechas en `OffsetDateTime` y zona `Europe/Madrid` para todo lo que sea mercado eléctrico.
- Nombres de tests en español describiendo el comportamiento: `compradorPagaCuandoElMercadoQuedaPorDebajo`.
- Esquema de BD solo con migraciones Flyway nuevas (`V<n>__descripcion.sql`); nunca editar una migración ya aplicada.
