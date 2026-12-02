package com.fran.ppa.notifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.notifications.application.AlertNotFoundException;
import com.fran.ppa.notifications.application.CreateAlertCommand;
import com.fran.ppa.notifications.application.CreateAlertUseCase;
import com.fran.ppa.notifications.application.TooManyAlertsException;
import com.fran.ppa.notifications.application.DeleteAlertUseCase;
import com.fran.ppa.notifications.application.GetAlertUseCase;
import com.fran.ppa.notifications.application.ListAlertNotificationsUseCase;
import com.fran.ppa.notifications.application.ListAlertsUseCase;
import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.AlertNotification;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.security.InMemoryUserConfig;
import com.fran.ppa.shared.security.SecurityConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AlertController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class})
class AlertControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean CreateAlertUseCase createUseCase;
    @MockitoBean GetAlertUseCase getUseCase;
    @MockitoBean ListAlertsUseCase listUseCase;
    @MockitoBean DeleteAlertUseCase deleteUseCase;
    @MockitoBean ListAlertNotificationsUseCase listNotificationsUseCase;

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final SimpleGrantedAuthority VIEWER = new SimpleGrantedAuthority("ROLE_VIEWER");

    private static PriceAlert alerta(String owner) {
        return new PriceAlert(ID, owner, new BigDecimal("50.00"), AlertDirection.ABOVE, true);
    }

    // ── Creación ──────────────────────────────────────────────────────────────

    @Test
    void creaAlertaConOwnerDelJwt() throws Exception {
        when(createUseCase.create(any())).thenReturn(alerta("viewer"));

        mvc.perform(post("/api/v1/alerts")
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdEurMwh\":50.00,\"direction\":\"ABOVE\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/alerts/" + ID))
                .andExpect(jsonPath("$.owner").value("viewer"));

        var captor = ArgumentCaptor.forClass(CreateAlertCommand.class);
        org.mockito.Mockito.verify(createUseCase).create(captor.capture());
        assertThat(captor.getValue().owner()).isEqualTo("viewer");
    }

    @Test
    void creaAlertaDevuelve400SiFaltaDirection() throws Exception {
        mvc.perform(post("/api/v1/alerts")
                        .with(jwt().authorities(VIEWER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdEurMwh\":50.00}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void creaAlertaDevuelve400CuandoUmbralTieneMasDeDosDecimales() throws Exception {
        mvc.perform(post("/api/v1/alerts")
                        .with(jwt().authorities(VIEWER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdEurMwh\":50.125,\"direction\":\"ABOVE\"}"))
                .andExpect(status().isBadRequest());
    }

    // ── Listado ───────────────────────────────────────────────────────────────

    @Test
    void listaAlertasFiltradasPorOwner() throws Exception {
        when(listUseCase.list(eq("viewer"), any()))
                .thenReturn(new PageResult<>(List.of(alerta("viewer")), 0, 20, 1, 1));

        mvc.perform(get("/api/v1/alerts?page=0&size=20")
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].owner").value("viewer"));
    }

    // ── Consulta ──────────────────────────────────────────────────────────────

    @Test
    void consultaAlertaDevuelve200() throws Exception {
        when(getUseCase.get(eq(ID), eq("viewer"))).thenReturn(alerta("viewer"));

        mvc.perform(get("/api/v1/alerts/" + ID)
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direction").value("ABOVE"));
    }

    @Test
    void consultaAlertaDevuelve404SiNoExiste() throws Exception {
        when(getUseCase.get(any(), any())).thenThrow(new AlertNotFoundException(ID));

        mvc.perform(get("/api/v1/alerts/" + ID)
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER)))
                .andExpect(status().isNotFound());
    }

    @Test
    void consultaAlertaAjenaDevuelve404() throws Exception {
        when(getUseCase.get(any(), any())).thenThrow(new AlertNotFoundException(ID));

        mvc.perform(get("/api/v1/alerts/" + ID)
                        .with(jwt().jwt(j -> j.subject("otro")).authorities(VIEWER)))
                .andExpect(status().isNotFound());
    }

    // ── Borrado ───────────────────────────────────────────────────────────────

    @Test
    void eliminaAlertaDevuelve204() throws Exception {
        mvc.perform(delete("/api/v1/alerts/" + ID)
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER)))
                .andExpect(status().isNoContent());
    }

    @Test
    void borraAlertaAjenaDevuelve404() throws Exception {
        doThrow(new AlertNotFoundException(ID)).when(deleteUseCase).delete(any(), any());

        mvc.perform(delete("/api/v1/alerts/" + ID)
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER)))
                .andExpect(status().isNotFound());
    }

    // ── Notificaciones ────────────────────────────────────────────────────────

    @Test
    void listaNotificacionesSolasDelOwner() throws Exception {
        var notif = new AlertNotification(ID, ID, "viewer",
                OffsetDateTime.parse("2026-11-01T10:00:00+01:00"),
                new BigDecimal("60.00"), AlertDirection.ABOVE);
        when(listNotificationsUseCase.list(eq("viewer"), any()))
                .thenReturn(new PageResult<>(List.of(notif), 0, 20, 1, 1));

        mvc.perform(get("/api/v1/alerts/notifications?page=0&size=20")
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(VIEWER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].alertId").value(ID.toString()));
    }

    @Test
    void crearConElMaximoDeAlertasAlcanzadoDevuelve409ConUnMensajeClaro() throws Exception {
        when(createUseCase.create(any())).thenThrow(new TooManyAlertsException(50));

        mvc.perform(post("/api/v1/alerts")
                        .with(jwt().jwt(j -> j.subject("viewer")).authorities(new SimpleGrantedAuthority("ROLE_VIEWER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdEurMwh\":50,\"direction\":\"ABOVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Has alcanzado el máximo de 50 alertas. Borra alguna para crear otra."));
    }
}
