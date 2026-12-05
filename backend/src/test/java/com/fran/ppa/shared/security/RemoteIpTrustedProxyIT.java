package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * M-3 de la auditoría de T10 sobre HTTP real: detrás de un proxy de confianza (como el balanceador de Render, que
 * llega por una IP privada), la IP del cliente sale de X-Forwarded-For y la petición cuenta como segura si el proxy
 * dice X-Forwarded-Proto: https (condición de HSTS). Tomcat toma la IP más a la derecha que no es de un proxy
 * de confianza, así que lo que ponga el cliente a la izquierda no sirve para esquivar el límite.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RemoteIpTrustedProxyIT extends AbstractKafkaIT {

    @LocalServerPort int port;
    @Autowired LoginRateLimiter limiter;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void sinIntentosPrevios() {
        limiter.reset();
    }

    private HttpResponse<String> loginFallido(String xForwardedFor) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", xForwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"nadie\",\"password\":\"mal\"}"))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> liveness(String... cabeceras) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health/liveness")).GET();
        if (cabeceras.length > 0) builder.headers(cabeceras);
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void cadaIpDeClienteTieneSuPropioContador() throws Exception {
        for (int i = 0; i < 5; i++) assertThat(loginFallido("203.0.113.10").statusCode()).isEqualTo(401);
        assertThat(loginFallido("203.0.113.10").statusCode()).as("sexto intento de la misma IP").isEqualTo(429);

        // Otra red: su primer intento no está bloqueado (con la IP del proxy compartida lo estaría).
        assertThat(loginFallido("203.0.113.11").statusCode()).isEqualTo(401);
    }

    @Test
    void unXForwardedForFalsoAlaIzquierdaNoEvitaElLimite() throws Exception {
        // El proxy añade la IP real al final de lo que mande el cliente: «falsa, real».
        for (int i = 1; i <= 5; i++) assertThat(loginFallido("198.51.100." + i + ", 203.0.113.20").statusCode()).isEqualTo(401);

        assertThat(loginFallido("198.51.100.99, 203.0.113.20").statusCode())
                .as("la IP que cuenta es la real, no la inventada").isEqualTo(429);
    }

    @Test
    void conXForwardedProtoHttpsLaRespuestaLlevaHsts() throws Exception {
        var respuesta = liveness("X-Forwarded-For", "203.0.113.30", "X-Forwarded-Proto", "https");

        assertThat(respuesta.headers().firstValue("Strict-Transport-Security")).isPresent()
                .get().asString().contains("max-age=31536000");
    }

    @Test
    void sinXForwardedProtoNoHayHstsPorqueLaPeticionNoEsSegura() throws Exception {
        assertThat(liveness("X-Forwarded-For", "203.0.113.31").headers().firstValue("Strict-Transport-Security")).isEmpty();
    }
}
