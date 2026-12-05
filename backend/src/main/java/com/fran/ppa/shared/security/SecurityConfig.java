package com.fran.ppa.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.HeaderWriter;
import org.springframework.security.web.header.writers.ContentSecurityPolicyHeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/** API sin estado protegida con JWT HS256. Roles ADMIN y VIEWER en memoria. */
@Configuration
public class SecurityConfig {

    /** CSP de la API: devuelve JSON y streams, nunca un documento que cargue nada, así que no se permite nada. */
    static final String API_CSP =
            "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

    /**
     * CSP de la interfaz de Swagger (que sí es un documento): solo recursos propios; los estilos en línea
     * son los que Swagger UI inserta al arrancar.
     */
    static final String SWAGGER_CSP = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data:; font-src 'self' data:; connect-src 'self'; object-src 'none'; "
            + "frame-ancestors 'none'; base-uri 'self'; form-action 'self'";

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    private static final ObjectMapper PROBLEM_DETAIL_MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                // Sondas de salud públicas (liveness y readiness solo devuelven el estado; los detalles, solo a un ADMIN).
                .requestMatchers("/actuator/health", "/actuator/health/**", "/v3/api-docs", "/v3/api-docs/**",
                        "/v3/api-docs.yaml", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/api/v1/auth/**").permitAll()
                .requestMatchers("/api/v1/alerts/**").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/**").authenticated()
                .requestMatchers("/api/v1/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            // Resolver por defecto: el JWT solo se acepta en la cabecera Authorization (nunca en la URL).
            .oauth2ResourceServer(oauth -> oauth
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
            .addFilterAfter(new LoginBodySizeLimitFilter(), CorsFilter.class)
            .headers(headers -> headers
                // Valores por defecto de Spring Security, declarados para que quitarlos sea una decisión y no un descuido.
                .contentTypeOptions(Customizer.withDefaults())
                .cacheControl(Customizer.withDefaults())
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
                .addHeaderWriter(contentSecurityPolicy(API_CSP, SWAGGER_CSP)))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) -> writeProblemDetail(res, HttpStatus.UNAUTHORIZED))
                .accessDeniedHandler((req, res, e) -> writeProblemDetail(res, HttpStatus.FORBIDDEN)));
        return http.build();
    }

    /** CSP estricta en toda la API y la de Swagger solo en las rutas de su interfaz. */
    private static HeaderWriter contentSecurityPolicy(String apiPolicy, String swaggerPolicy) {
        var swaggerUi = PathPatternRequestMatcher.withDefaults();
        RequestMatcher swagger = new OrRequestMatcher(
                swaggerUi.matcher("/swagger-ui/**"), swaggerUi.matcher("/swagger-ui.html"));
        HeaderWriter forSwagger = new DelegatingRequestMatcherHeaderWriter(
                swagger, new ContentSecurityPolicyHeaderWriter(swaggerPolicy));
        HeaderWriter forApi = new DelegatingRequestMatcherHeaderWriter(
                new NegatedRequestMatcher(swagger), new ContentSecurityPolicyHeaderWriter(apiPolicy));
        return (request, response) -> {
            forSwagger.writeHeaders(request, response);
            forApi.writeHeaders(request, response);
        };
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        var conv = new JwtGrantedAuthoritiesConverter();
        conv.setAuthoritiesClaimName("role");
        conv.setAuthorityPrefix("ROLE_");
        var jwtConv = new JwtAuthenticationConverter();
        jwtConv.setJwtGrantedAuthoritiesConverter(conv);
        return jwtConv;
    }

    /** HS256 pide una clave de al menos 256 bits: con menos, el login fallaría con un 500 en vez de no arrancar. */
    static final int JWT_SECRET_MIN_BYTES = 32;

    /** El valor por defecto de application.yml, público en el repositorio: solo vale para desarrollo. */
    static final String DEV_JWT_SECRET = "dev-secret-dev-secret-dev-secret-32b";

    @Bean
    SecretKey jwtKey(@Value("${app.security.jwt-secret}") String secret) {
        return jwtKeyFrom(secret);
    }

    static SecretKey jwtKeyFrom(String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < JWT_SECRET_MIN_BYTES) {
            throw new IllegalStateException("app.security.jwt-secret (JWT_SECRET) debe tener al menos "
                    + JWT_SECRET_MIN_BYTES + " bytes y tiene " + bytes.length
                    + ". Genera uno con: openssl rand -base64 48");
        }
        if (DEV_JWT_SECRET.equals(secret)) {
            log.warn("Se está usando el secreto JWT de desarrollo, que es público: cualquiera podría firmar "
                    + "un token de ADMIN. Define JWT_SECRET en cualquier entorno que no sea local.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey, @Value("${app.security.jwt-issuer}") String issuer) {
        var decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        // Valida la caducidad (exp, nbf) y que el emisor (iss) sea el nuestro.
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") List<String> origins) {
        if (origins.contains("*")) {
            throw new IllegalStateException(
                    "app.cors.allowed-origins no puede contener '*': especifica orígenes explícitos");
        }
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        // Sin esto el navegador oculta Retry-After al frontend en un 429 entre orígenes distintos.
        config.setExposedHeaders(List.of("Retry-After"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private static void writeProblemDetail(
            HttpServletResponse response,
            HttpStatus status) throws IOException {
        writeProblemDetail(response, status, null);
    }

    static void writeProblemDetail(
            HttpServletResponse response,
            HttpStatus status,
            String detail) throws IOException {
        var pd = ProblemDetail.forStatus(status);
        if (detail != null) pd.setDetail(detail);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8); // por defecto saldría ISO-8859-1
        PROBLEM_DETAIL_MAPPER.writeValue(response.getWriter(), pd);
    }
}
