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

## Lecciones del proyecto (Spring Boot 4 + Testcontainers 2)
- `@DataJpaTest` está en `org.springframework.boot.data.jpa.test.autoconfigure` y requiere `spring-boot-starter-data-jpa-test`. `@WebMvcTest` necesita `spring-boot-starter-webmvc-test`.
- Testcontainers 2.x: `org.testcontainers.postgresql.PostgreSQLContainer` (no genérica). Artefactos `testcontainers-postgresql`, `testcontainers-junit-jupiter`.
- Contenedor siempre `static` con `@Container @ServiceConnection` e imagen `postgres:16` (la misma que `docker-compose.yml`). `@AutoConfigureTestDatabase(replace = NONE)`.
- Las queries nativas `@Modifying` llevan `flushAutomatically = true, clearAutomatically = true` para no leer entidades cacheadas.
- Fechas `TIMESTAMPTZ`: comparar con `isAtSameInstantAs`, nunca con `isEqualTo`. Usar horas con offset `+01:00`.
- Importes: `new BigDecimal("50.00")` y `isEqualByComparingTo`, nunca `double` ni `isEqualTo`.
- `@WebMvcTest` en Spring Boot 4 no detecta solo `SecurityConfig` ni el `GlobalExceptionHandler`: añade `@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class})` (desde T9: `InMemoryUserConfig` es necesario porque `SecurityConfig` usa el `PasswordEncoder` y `UserDetailsService` que define). Dobles con `@MockitoBean` (`@MockBean` ya no existe). Starters: `spring-boot-starter-webmvc-test` y `spring-boot-starter-security-test`.
- Autenticación en tests `@WebMvcTest`: usa `SecurityMockMvcRequestPostProcessors.jwt()` con `.jwt(j -> j.subject("viewer")).authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))`. Los tests de reglas de acceso van en `SecurityRulesTest`; los de comportamiento de cada controlador añaden `.with(jwt(ADMIN))` a todas las peticiones.
- Para tests de `AuthController` que ejercen el login real, incluir `AuthService.class` en el `@Import`.
