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
 * La otra cara de M-3: si el salto anterior NO está entre los proxies de confianza (aquí se deja solo una IP
 * ajena, como pasaría si Render usara un rango que no es privado), Tomcat ignora X-Forwarded-For y X-Forwarded-Proto:
 * todos los clientes comparten la IP del proxy y no hay HSTS. Es el síntoma que describe la verificación de T21 y
 * lo que se arregla con REMOTE_IP_INTERNAL_PROXIES.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.tomcat.remoteip.internal-proxies=10.255.255.254/32")
class RemoteIpUntrustedProxyIT extends AbstractKafkaIT {

    @LocalServerPort int port;
    @Autowired LoginRateLimiter limiter;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void sinIntentosPrevios() {
        limiter.reset();
    }

    private int loginFallido(String xForwardedFor) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", xForwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"nadie\",\"password\":\"mal\"}"))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    void conUnProxyQueNoEsDeConfianzaTodosLosClientesCompartenContador() throws Exception {
        for (int i = 1; i <= 5; i++) assertThat(loginFallido("203.0.113." + i)).isEqualTo(401);

        assertThat(loginFallido("203.0.113.200")).as("otra IP «de cliente», pero se ve la del proxy").isEqualTo(429);
    }

    @Test
    void conUnProxyQueNoEsDeConfianzaNoHayHsts() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health/liveness"))
                .header("X-Forwarded-Proto", "https").header("X-Forwarded-For", "203.0.113.50").GET().build();

        var respuesta = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(respuesta.headers().firstValue("Strict-Transport-Security")).isEmpty();
    }
}
