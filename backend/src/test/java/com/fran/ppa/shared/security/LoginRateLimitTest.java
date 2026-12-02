package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.shared.config.ClockConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** El límite de intentos de login visto desde HTTP, con los límites por defecto (5 por IP, 10 por usuario). */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class, AuthService.class,
        LoginRateLimiter.class, ClockConfig.class})
class LoginRateLimitTest {

    @Autowired MockMvc mvc;
    @Autowired LoginRateLimiter limiter;

    @BeforeEach
    void sinIntentosPrevios() {
        limiter.reset();
    }

    private ResultActions login(String usuario, String clave, String ip) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                .with(r -> { r.setRemoteAddr(ip); return r; })
                .header("Origin", "http://localhost:4200")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + usuario + "\",\"password\":\"" + clave + "\"}"));
    }

    @Test
    void cincoFallosDevuelven401YElSextoIntentoDevuelve429() throws Exception {
        for (int i = 0; i < 5; i++) login("admin", "mal", "9.9.9.9").andExpect(status().isUnauthorized());

        login("admin", "mal", "9.9.9.9").andExpect(status().isTooManyRequests());
    }

    @Test
    void el429LlevaRetryAfterUnMensajeEnEspanolYLasCabecerasDeSeguridad() throws Exception {
        for (int i = 0; i < 5; i++) login("admin", "mal", "9.9.9.9");

        login("admin", "mal", "9.9.9.9")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(header().string("Content-Type", containsString("application/problem+json")))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.retryAfterSeconds").value(60))
                .andExpect(jsonPath("$.detail").value(containsString("Inténtalo de nuevo en 60 s")))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void elNavegadorPuedeLeerRetryAfterEntreOrigenes() throws Exception {
        for (int i = 0; i < 5; i++) login("admin", "mal", "9.9.9.9");

        login("admin", "mal", "9.9.9.9")
                .andExpect(header().string("Access-Control-Expose-Headers", containsString("Retry-After")))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
    }

    @Test
    void bloqueadoNoSeComprobabaLaContrasenaAsiQueNiLaCorrectaEntra() throws Exception {
        for (int i = 0; i < 5; i++) login("admin", "mal", "9.9.9.9");

        login("admin", "admin", "9.9.9.9").andExpect(status().isTooManyRequests());
    }

    @Test
    void unLoginCorrectoReiniciaElContadorDeFallos() throws Exception {
        for (int i = 0; i < 4; i++) login("admin", "mal", "9.9.9.9");
        login("admin", "admin", "9.9.9.9").andExpect(status().isOk());

        for (int i = 0; i < 4; i++) login("admin", "mal", "9.9.9.9").andExpect(status().isUnauthorized());
        login("admin", "admin", "9.9.9.9").andExpect(status().isOk());
    }

    @Test
    void losLoginsCorrectosNoCuentanAunqueSeanMuchos() throws Exception {
        for (int i = 0; i < 20; i++) login("admin", "admin", "9.9.9.9").andExpect(status().isOk());
    }

    @Test
    void otraIpNoQuedaBloqueadaPorLosFallosDeLaPrimera() throws Exception {
        for (int i = 0; i < 6; i++) login("admin", "mal", "9.9.9.9");

        login("admin", "admin", "8.8.8.8").andExpect(status().isOk());
    }

    @Test
    void unAtaqueDistribuidoContraUnUsuarioSeFrenaPorUsuarioAunqueCadaIpSoloFalleUnaVez() throws Exception {
        for (int i = 0; i < 10; i++) login("admin", "mal", "7.7.7." + i).andExpect(status().isUnauthorized());

        login("admin", "admin", "7.7.7.100").andExpect(status().isTooManyRequests());
        login("viewer", "viewer", "7.7.7.100").andExpect(status().isOk());
    }

    @Test
    void laPeticionInvalidaConUn400NoCuentaComoIntentoFallido() throws Exception {
        for (int i = 0; i < 10; i++) login("", "x", "9.9.9.9").andExpect(status().isBadRequest());

        login("admin", "admin", "9.9.9.9").andExpect(status().isOk());
    }

    /** Lanza N logins incorrectos a la vez (cada uno desde la IP que da {@code ipDe}) y devuelve los códigos HTTP. */
    private List<Integer> enParalelo(int n, java.util.function.IntFunction<String> ipDe) throws Exception {
        var pool = Executors.newFixedThreadPool(n);
        try {
            var listos = new CountDownLatch(n);
            var salida = new CountDownLatch(1);
            var resultados = new ArrayList<Future<Integer>>();
            for (int i = 0; i < n; i++) {
                int numero = i;
                resultados.add(pool.submit(() -> {
                    listos.countDown();
                    salida.await();
                    return login("admin", "mal", ipDe.apply(numero)).andReturn().getResponse().getStatus();
                }));
            }
            listos.await();
            salida.countDown();
            var codigos = new ArrayList<Integer>();
            for (var r : resultados) codigos.add(r.get());
            return codigos;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void veinteLoginsIncorrectosEnParaleloDesdeUnaIpSoloDejanPasarCinco() throws Exception {
        var codigos = enParalelo(20, i -> "9.9.9.9");

        assertThat(codigos.stream().filter(c -> c == 401)).hasSize(5);
        assertThat(codigos.stream().filter(c -> c == 429)).hasSize(15);
    }

    @Test
    void treintaLoginsEnParaleloDesdeIpDistintasContraUnUsuarioSoloDejanPasarDiez() throws Exception {
        var codigos = enParalelo(30, i -> "6.6.6." + i);

        assertThat(codigos.stream().filter(c -> c == 401)).hasSize(10);
        assertThat(codigos.stream().filter(c -> c == 429)).hasSize(20);
    }

    @Test
    void quienYaHabiaEntradoDesdeUnaIpSigueEntrandoAunqueOtrosAgotenLosIntentosDeSuUsuario() throws Exception {
        login("admin", "admin", "7.7.7.7").andExpect(status().isOk());
        for (int i = 0; i < 10; i++) login("admin", "mal", "5.5.5." + i).andExpect(status().isUnauthorized());

        login("admin", "admin", "5.5.5.99").andExpect(status().isTooManyRequests()); // IP nueva: bloqueada
        login("admin", "admin", "7.7.7.7").andExpect(status().isOk());                // par conocido: pasa
    }
}
