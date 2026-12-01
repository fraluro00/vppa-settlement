package com.fran.ppa.shared.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.shared.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class, AuthService.class})
class AuthControllerTest {

    @Autowired MockMvc mvc;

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
}
