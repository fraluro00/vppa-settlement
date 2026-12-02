package com.fran.ppa.shared.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.contracts.application.CreateContractUseCase;
import com.fran.ppa.contracts.application.GetContractUseCase;
import com.fran.ppa.contracts.application.ListContractsUseCase;
import com.fran.ppa.contracts.application.UpdateContractUseCase;
import com.fran.ppa.contracts.infrastructure.ContractController;
import com.fran.ppa.notifications.application.CreateAlertUseCase;
import com.fran.ppa.notifications.application.DeleteAlertUseCase;
import com.fran.ppa.notifications.application.GetAlertUseCase;
import com.fran.ppa.notifications.application.ListAlertNotificationsUseCase;
import com.fran.ppa.notifications.application.ListAlertsUseCase;
import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.notifications.infrastructure.AlertController;
import com.fran.ppa.notifications.infrastructure.NotificationStreamController;
import com.fran.ppa.prices.application.FindPricesUseCase;
import com.fran.ppa.prices.application.IngestDailyPricesUseCase;
import com.fran.ppa.prices.infrastructure.PriceController;
import com.fran.ppa.settlement.application.ListSettlementsUseCase;
import com.fran.ppa.settlement.application.RunSettlementUseCase;
import com.fran.ppa.settlement.infrastructure.SettlementController;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.math.BigDecimal;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({ContractController.class, PriceController.class, SettlementController.class, AlertController.class,
        NotificationStreamController.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class,
        SseExecutorTestConfig.class})
class SecurityRulesTest {

    @Autowired MockMvc mvc;
    @Autowired JwtEncoder jwtEncoder;
    @Value("${app.security.jwt-issuer}") String issuer;

    @MockitoBean CreateContractUseCase createContractUseCase;
    @MockitoBean GetContractUseCase getContractUseCase;
    @MockitoBean ListContractsUseCase listContractsUseCase;
    @MockitoBean UpdateContractUseCase updateContractUseCase;
    @MockitoBean FindPricesUseCase findPricesUseCase;
    @MockitoBean IngestDailyPricesUseCase ingestDailyPricesUseCase;
    @MockitoBean RunSettlementUseCase runSettlementUseCase;
    @MockitoBean ListSettlementsUseCase listSettlementsUseCase;
    @MockitoBean CreateAlertUseCase createAlertUseCase;
    @MockitoBean GetAlertUseCase getAlertUseCase;
    @MockitoBean ListAlertsUseCase listAlertsUseCase;
    @MockitoBean DeleteAlertUseCase deleteAlertUseCase;
    @MockitoBean ListAlertNotificationsUseCase listAlertNotificationsUseCase;

    private static final SimpleGrantedAuthority VIEWER = new SimpleGrantedAuthority("ROLE_VIEWER");

    private static final String CONTRACT_BODY = """
            {"counterparty":"Acme","type":"VIRTUAL","technology":"SOLAR",
             "fixedPriceEurMwh":50.00,"capacityMw":10.00,"startDate":"2026-01-01"}""";

    @Test
    void sinTokenDevuelve401() throws Exception {
        mvc.perform(get("/api/v1/contracts"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void viewerEnWriteContractsDevuelve403() throws Exception {
        mvc.perform(post("/api/v1/contracts")
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CONTRACT_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerEnDeleteContractsDevuelve403() throws Exception {
        mvc.perform(delete("/api/v1/contracts/" + UUID.randomUUID())
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerEnIngestDevuelve403() throws Exception {
        mvc.perform(post("/api/v1/prices/ingest?date=2026-11-10")
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerEnRunDevuelve403() throws Exception {
        mvc.perform(post("/api/v1/settlements/run?period=2026-11")
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerCreaAlertaNoDevuelve403() throws Exception {
        var id = UUID.fromString("00000000-0000-0000-0000-000000000099");
        when(createAlertUseCase.create(any()))
                .thenReturn(new PriceAlert(id, "viewer", new BigDecimal("50.00"), AlertDirection.ABOVE, true));

        mvc.perform(post("/api/v1/alerts")
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdEurMwh\":50.00,\"direction\":\"ABOVE\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void preflightCorsNoRequiereToken() throws Exception {
        mvc.perform(options("/api/v1/contracts")
                        .header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk());
    }

    @Test
    void accessTokenQueryParamEnContractsDevuelve401() throws Exception {
        mvc.perform(get("/api/v1/contracts?access_token=tok"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accessTokenValidoEnLaUrlDelStreamDevuelve401() throws Exception {
        // Aunque el JWT sea válido y esté bien firmado, en la URL se ignora: solo vale la cabecera.
        mvc.perform(get("/api/v1/notifications/stream?access_token=" + tokenFirmado("viewer", "VIEWER")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void streamConTokenEnCabeceraSeAbre() throws Exception {
        mvc.perform(get("/api/v1/notifications/stream")
                        .header("Authorization", "Bearer " + tokenFirmado("viewer", "VIEWER"))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                // El comentario inicial hace que las cabeceras y el primer byte salgan al instante.
                .andExpect(content().string(": connected\n\n"));
    }

    @Test
    void streamSinTokenDevuelve401() throws Exception {
        mvc.perform(get("/api/v1/notifications/stream"))
                .andExpect(status().isUnauthorized());
    }

    // ── Validación del emisor (iss) y de la caducidad ─────────────────────────

    @Test
    void tokenFirmadoPeroSinEmisorDevuelve401() throws Exception {
        // Es el caso de las sesiones abiertas antes de exigir el iss: deben volver a iniciar sesión.
        mvc.perform(get("/api/v1/notifications/stream")
                        .header("Authorization", "Bearer " + token("viewer", "VIEWER", null, enUnaHora())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenDeOtroEmisorDevuelve401() throws Exception {
        mvc.perform(get("/api/v1/notifications/stream")
                        .header("Authorization",
                                "Bearer " + token("viewer", "VIEWER", "otra-aplicacion", enUnaHora())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenConElEmisorDeOtraMayusculaDevuelve401() throws Exception {
        mvc.perform(get("/api/v1/alerts")
                        .header("Authorization",
                                "Bearer " + token("viewer", "VIEWER", issuer.toUpperCase(), enUnaHora())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenCaducadoConElEmisorCorrectoDevuelve401() throws Exception {
        mvc.perform(get("/api/v1/notifications/stream")
                        .header("Authorization",
                                "Bearer " + token("viewer", "VIEWER", issuer, Instant.now().minusSeconds(60))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenConElEmisorCorrectoPeroFirmadoConOtraClaveDevuelve401() throws Exception {
        var otraClave = new SecretKeySpec(
                "otra-clave-otra-clave-otra-clave-32".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var otroEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(otraClave));
        var token = firmar(otroEncoder, "viewer", "VIEWER", issuer, enUnaHora());

        mvc.perform(get("/api/v1/notifications/stream").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    private static Instant enUnaHora() {
        return Instant.now().plusSeconds(3600);
    }

    /** JWT real firmado con la clave de la aplicación y con el emisor correcto, como el que emite el login. */
    private String tokenFirmado(String username, String role) {
        return token(username, role, issuer, enUnaHora());
    }

    /** JWT firmado con la clave de la aplicación; {@code iss} nulo = sin emisor. */
    private String token(String username, String role, String iss, Instant expiresAt) {
        return firmar(jwtEncoder, username, role, iss, expiresAt);
    }

    private static String firmar(JwtEncoder encoder, String username, String role, String iss, Instant expiresAt) {
        var claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .subject(username)
                .claim("role", role)
                .issuedAt(expiresAt.minusSeconds(3600))
                .expiresAt(expiresAt);
        if (iss != null) claims.issuer(iss);
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }
}
