package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fran.ppa.shared.config.ClockConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class, AuthService.class,
        LoginRateLimiter.class, ClockConfig.class})
class AuthControllerTest {

    @Autowired MockMvc mvc;
    @Autowired JwtDecoder decoder;
    @Autowired LoginRateLimiter rateLimiter;
    @Value("${app.security.jwt-issuer}") String issuer;

    /** Los tests de tamaños hacen varios intentos fallidos desde la misma IP: no deben arrastrarse de uno a otro. */
    @BeforeEach
    void sinIntentosPrevios() {
        rateLimiter.reset();
    }

    @Test
    void loginCorrectorDevuelveTokenJwt() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.expiresIn").value(3600));
    }

    @Test
    void loginIncorrectorDevuelve401() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginSinBodyDevuelve400() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    // ── Tamaños de entrada ────────────────────────────────────────────────────

    private String login(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    @Test
    void usuarioDeMasDe64CaracteresDevuelve400ConErrorEnElCampo() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("u".repeat(65), "x")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("username"))
                .andExpect(jsonPath("$.errors[0].message").value("no puede superar 64 caracteres"));
    }

    @Test
    void usuarioDe64CaracteresLlegaALaAutenticacion() throws Exception {
        // Pasa la validación y falla después, por credenciales: 401, no 400.
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("u".repeat(64), "x")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void contrasenaDeMasDe72BytesAsciiDevuelve400() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin", "p".repeat(73))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("72 bytes")));
    }

    @Test
    void contrasenaDe72BytesAsciiLlegaALaAutenticacion() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin", "p".repeat(72))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void contrasenaConCaracteresMultibyteSeLimitaPorBytesNoPorCaracteres() throws Exception {
        // 37 «é» son solo 37 caracteres, pero 74 bytes en UTF-8: supera el límite de bcrypt.
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin", "é".repeat(37))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"));
    }

    @Test
    void contrasenaMultibyteDentroDeLos72BytesLlegaALaAutenticacion() throws Exception {
        // 36 «é» = 72 bytes exactos.
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin", "é".repeat(36))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void contrasenaConEmojisSeLimitaPorBytes() throws Exception {
        // 19 emojis = 76 bytes (aunque en caracteres Unicode sean solo 19).
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin", "😀".repeat(19))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin", "😀".repeat(18))))
                .andExpect(status().isUnauthorized());
    }

    // ── Claims del token ──────────────────────────────────────────────────────

    private Jwt loginComoAdmin() throws Exception {
        var body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var token = new ObjectMapper().readTree(body).get("token").asText();
        return decoder.decode(token); // el decoder de la aplicación: firma, caducidad y emisor
    }

    @Test
    void elTokenDelLoginLlevaElEmisorConfigurado() throws Exception {
        var jwt = loginComoAdmin();

        // Se lee como texto: el emisor no es una URL y Jwt.getIssuer() intentaría convertirlo a una.
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(issuer).isEqualTo("ppa-settlement");
    }

    @Test
    void elTokenDelLoginLlevaUnJtiQueEsUnUuid() throws Exception {
        var jti = loginComoAdmin().getId();

        assertThat(jti).isNotBlank();
        assertThat(UUID.fromString(jti)).hasToString(jti);
    }

    @Test
    void cadaLoginEmiteUnJtiDistinto() throws Exception {
        var primero = loginComoAdmin().getId();
        var segundo = loginComoAdmin().getId();

        assertThat(primero).isNotEqualTo(segundo);
    }

    @Test
    void elTokenConservaSujetoRolYUnaHoraDeVida() throws Exception {
        var jwt = loginComoAdmin();

        assertThat(jwt.getSubject()).isEqualTo("admin");
        assertThat(jwt.<String>getClaim("role")).isEqualTo("ADMIN");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void elTokenYLaRespuestaLlevanElNombreCanonicoAunqueSeEscribaConOtraGrafia() throws Exception {
        var body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ADMIN\",\"password\":\"admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andReturn().getResponse().getContentAsString();
        var token = new ObjectMapper().readTree(body).get("token").asText();

        assertThat(decoder.decode(token).getSubject()).isEqualTo("admin");
    }

    @Test
    void laRespuestaDelLoginIncluyeElUsuarioEnMinusculasTalComoEstaDado() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"viewer\",\"password\":\"viewer\"}"))
                .andExpect(jsonPath("$.username").value("viewer"))
                .andExpect(jsonPath("$.role").value("VIEWER"));
    }
}
