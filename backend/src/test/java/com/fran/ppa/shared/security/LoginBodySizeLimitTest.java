package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.shared.config.ClockConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** El login es público: su cuerpo tiene tope (4 KB) y lo que lo pase devuelve 413 sin llegar a leerse entero. */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class, AuthService.class,
        LoginRateLimiter.class, ClockConfig.class})
class LoginBodySizeLimitTest {

    private static final int MAX = LoginBodySizeLimitFilter.MAX_BODY_BYTES;

    @Autowired MockMvc mvc;
    @Autowired LoginRateLimiter limiter;

    @BeforeEach
    void sinIntentosPrevios() {
        limiter.reset();
    }

    /** Un JSON de login válido relleno con un campo desconocido hasta que ocupe exactamente {@code bytes}. */
    private static byte[] loginDe(int bytes, String password) {
        var base = "{\"username\":\"admin\",\"password\":\"" + password + "\",\"relleno\":\"\"}";
        int falta = bytes - base.getBytes(StandardCharsets.UTF_8).length;
        var json = base.replace("\"relleno\":\"\"", "\"relleno\":\"" + "a".repeat(falta) + "\"");
        var salida = json.getBytes(StandardCharsets.UTF_8);
        if (salida.length != bytes) throw new IllegalStateException("tamaño " + salida.length);
        return salida;
    }

    private ResultActions login(byte[] cuerpo) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                .header("Origin", "http://localhost:4200")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    void uncuerpoDeExactamente4KBSeProcesaConNormalidad() throws Exception {
        login(loginDe(MAX, "mal")).andExpect(status().isUnauthorized());
        login(loginDe(MAX, "admin")).andExpect(status().isOk());
    }

    @Test
    void unCuerpoDeUnByteMasDe4KBDevuelve413() throws Exception {
        login(loginDe(MAX + 1, "admin")).andExpect(status().isContentTooLarge());
    }

    @Test
    void unCuerpoEnormeDevuelve413() throws Exception {
        login(loginDe(5 * 1024 * 1024, "admin")).andExpect(status().isContentTooLarge());
    }

    /** Una petición sin Content-Length, como las que llegan con Transfer-Encoding: chunked. */
    private static MockHttpServletRequest chunked(byte[] cuerpo) {
        var request = new MockHttpServletRequest("POST", SecurityLoginPath.PATH) {
            @Override public int getContentLength() { return -1; }
            @Override public long getContentLengthLong() { return -1; }
        };
        request.setRequestURI(SecurityLoginPath.PATH);
        request.setContent(cuerpo);
        return request;
    }

    private static final class SecurityLoginPath {
        static final String PATH = LoginBodySizeLimitFilter.LOGIN_PATH;
    }

    @Test
    void sinContentLengthTambienSeRechazaLoQueNoCabe() throws Exception {
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();

        new LoginBodySizeLimitFilter().doFilter(chunked(loginDe(MAX + 1, "admin")), response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(chain.getRequest()).as("no debe llegar a la cadena").isNull();
    }

    @Test
    void sinContentLengthSePasaElQueCabeYElControladorPuedeLeerloEntero() throws Exception {
        var cuerpo = loginDe(MAX, "admin");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();

        new LoginBodySizeLimitFilter().doFilter(chunked(cuerpo), response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        var recibido = chain.getRequest();
        assertThat(recibido.getInputStream().readAllBytes()).isEqualTo(cuerpo);
        assertThat(recibido.getContentLengthLong()).isEqualTo(MAX);
        assertThat(((jakarta.servlet.http.HttpServletRequest) recibido).getReader().lines()
                .collect(java.util.stream.Collectors.joining())).isEqualTo(new String(cuerpo, StandardCharsets.UTF_8));
    }

    /** Lo que lee un controlador que pide el lector (no el flujo) con el charset que declara la petición. */
    private static String leidoConLector(String charset, byte[] cuerpo) throws Exception {
        var request = new MockHttpServletRequest("POST", LoginBodySizeLimitFilter.LOGIN_PATH);
        request.setRequestURI(LoginBodySizeLimitFilter.LOGIN_PATH);
        if (charset != null) request.setCharacterEncoding(charset);
        request.setContent(cuerpo);
        var leido = new StringBuilder();
        new LoginBodySizeLimitFilter().doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            try (var reader = req.getReader()) {
                reader.lines().forEach(leido::append);
            }
        });
        return leido.toString();
    }

    @Test
    void elLectorUsaElCharsetDeLaPeticionYUtf8SiFaltaOEsInvalido() throws Exception {
        var texto = "{\"username\":\"añ\"}";

        assertThat(leidoConLector("ISO-8859-1", texto.getBytes(StandardCharsets.ISO_8859_1))).isEqualTo(texto);
        assertThat(leidoConLector("UTF-8", texto.getBytes(StandardCharsets.UTF_8))).isEqualTo(texto);
        assertThat(leidoConLector(null, texto.getBytes(StandardCharsets.UTF_8))).as("sin charset").isEqualTo(texto);
        assertThat(leidoConLector("x-no-existe", texto.getBytes(StandardCharsets.UTF_8)))
                .as("charset que la JVM no conoce").isEqualTo(texto);
        assertThat(leidoConLector("nombre no valido", texto.getBytes(StandardCharsets.UTF_8)))
                .as("nombre de charset ilegal").isEqualTo(texto);
    }

    @Test
    void conUnContentLengthMayorQueElTopeNiSiquieraSeLeeElCuerpo() throws Exception {
        var request = new MockHttpServletRequest("POST", LoginBodySizeLimitFilter.LOGIN_PATH) {
            @Override public long getContentLengthLong() { return MAX + 1; }
            @Override public jakarta.servlet.ServletInputStream getInputStream() {
                throw new AssertionError("no debería leerse el cuerpo");
            }
        };
        request.setRequestURI(LoginBodySizeLimitFilter.LOGIN_PATH);
        var response = new MockHttpServletResponse();

        new LoginBodySizeLimitFilter().doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(413);
    }

    @Test
    void el413EsUnProblemDetailEnUtf8ConLasCabecerasDeSeguridadYDeCors() throws Exception {
        login(loginDe(MAX + 1, "admin"))
                .andExpect(status().isContentTooLarge())
                .andExpect(header().string("Content-Type", containsString("application/problem+json")))
                .andExpect(header().string("Content-Type", containsString("UTF-8")))
                .andExpect(jsonPath("$.status").value(413))
                .andExpect(jsonPath("$.detail").value("El cuerpo de la petición no puede superar 4096 bytes."))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", SecurityConfig.API_CSP))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
    }

    @Test
    void laRutaConLetrasCodificadasTambienTieneElTope() throws Exception {
        for (var ruta : new String[] {"/api/v1/auth/%6cogin", "/api/v1/auth/log%69n", "/api/v1/auth/%6C%6F%67%69%6E"}) {
            mvc.perform(post(java.net.URI.create(ruta)).contentType(MediaType.APPLICATION_JSON)
                            .content(loginDe(MAX + 1, "admin")))
                    .andExpect(status().isContentTooLarge());
        }
    }

    @Test
    void laRutaCodificadaSigueFuncionandoComoLoginConUnCuerpoNormal() throws Exception {
        mvc.perform(post(java.net.URI.create("/api/v1/auth/%6cogin")).contentType(MediaType.APPLICATION_JSON)
                        .content(loginDe(200, "admin")))
                .andExpect(status().isOk());
    }

    @Test
    void elFiltroComparaLaRutaDecodificadaYNoLaUriCruda() throws Exception {
        for (var ruta : new String[] {"/api/v1/auth/%6cogin", "/api/v1/auth/log%69n"}) {
            var request = new MockHttpServletRequest("POST", ruta);
            request.setRequestURI(ruta);
            request.setContent(loginDe(MAX + 1, "admin"));
            var response = new MockHttpServletResponse();

            new LoginBodySizeLimitFilter().doFilter(request, response, new MockFilterChain());

            assertThat(response.getStatus()).as(ruta).isEqualTo(413);
        }
    }

    @Test
    void otrasRutasYMetodosNoSeFiltranAunqueSeParezcan() throws Exception {
        for (var caso : new String[][] {{"GET", "/api/v1/auth/login"}, {"POST", "/api/v1/auth/loginx"},
                {"POST", "/api/v1/auth/%6cogin/extra"}, {"POST", "/api/v1/contracts"}}) {
            var request = new MockHttpServletRequest(caso[0], caso[1]);
            request.setRequestURI(caso[1]);
            request.setContent(loginDe(MAX + 1, "admin"));
            var response = new MockHttpServletResponse();
            var chain = new MockFilterChain();

            new LoginBodySizeLimitFilter().doFilter(request, response, chain);

            assertThat(response.getStatus()).as(caso[0] + " " + caso[1]).isNotEqualTo(413);
            assertThat(chain.getRequest()).as("llega a la cadena: " + caso[1]).isNotNull();
        }
    }

    @Test
    void uncuerpoRechazadoPorTamanoNoCuentaComoIntentoFallido() throws Exception {
        for (int i = 0; i < 20; i++) login(loginDe(MAX + 1, "admin")).andExpect(status().isContentTooLarge());

        login(loginDe(200, "admin")).andExpect(status().isOk());
    }

    @Test
    void elTopeSoloAfectaAlLoginYNoAOtrasRutas() throws Exception {
        // Otra ruta pública con un cuerpo grande llega al handler (404 de la ruta inexistente), no al filtro.
        mvc.perform(post("/api/v1/auth/otra").contentType(MediaType.APPLICATION_JSON).content(loginDe(MAX + 1, "x")))
                .andExpect(status().is(org.hamcrest.Matchers.not(413)));
        mvc.perform(get("/api/v1/auth/login")).andExpect(status().is(org.hamcrest.Matchers.not(413)));
    }

    @Test
    void elJsonRechazadoNoSeLlegaAParsear() throws Exception {
        // Un cuerpo enorme y malformado da 413, no 400: se corta antes de que Jackson lo lea.
        login(("{" + "x".repeat(MAX * 2)).getBytes(StandardCharsets.UTF_8)).andExpect(status().isContentTooLarge());
    }
}
