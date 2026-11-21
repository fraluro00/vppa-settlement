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

## Separación unitarios / IT
- Los tests `*IT.java` los ejecuta **maven-failsafe-plugin** (`./mvnw verify`). Surefire (`./mvnw test`) solo corre los `*Test.java`.
- CI usa `./mvnw verify` para incluir ambos grupos. En local, `./mvnw test` para ciclo rápido; `./mvnw verify` antes de commit/PR.
- Regla: cualquier test que levante Testcontainers debe nombrarse `*IT.java`.

## Integración Kafka (desde T12)
- Clase base `AbstractKafkaIT` en `shared/kafka/`: `@SpringBootTest` con `KafkaContainer` y `PostgreSQLContainer` como campos `protected static` arrancados en `static {}`. Sin `@Testcontainers`/`@Container` para que el contexto de Spring se cachee entre clases.
- `@ServiceConnection` en los campos `static` propaga bootstrap servers y datasource a Spring Boot sin `@DynamicPropertySource`.
- Consumidor de prueba: `KafkaConsumer<String, String>` con `group.id` aleatorio; filtra por clave (`rec.key().equals(key)`), nunca por orden de llegada.
- Espera asíncrona con `Awaitility.await().atMost(10, SECONDS).untilAsserted(...)`.
- Test de rollback: `txTemplate.executeWithoutResult(status -> { publisher.publish(...); throw new RuntimeException("boom"); })` + `await().during(2s).atMost(3s).untilAsserted(() -> assertThat(pollByKey(...)).isNull())`.
- Test de `fallbackExecution`: llama `publisher.publish(event)` **sin** envolver en transacción → el mensaje SÍ llega (porque `fallbackExecution=true`).
- `ApplicationContextTest`: `@SpringBootTest @TestPropertySource(properties = "spring.kafka.bootstrap-servers=localhost:1")` con solo `PostgreSQLContainer` → garantiza que `KafkaAdmin.fatalIfBrokerNotAvailable=false` no tumba el contexto en CI.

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
