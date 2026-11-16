package com.fran.ppa.notifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.notifications.application.AlertNotFoundException;
import com.fran.ppa.notifications.application.CreateAlertCommand;
import com.fran.ppa.notifications.application.CreateAlertUseCase;
import com.fran.ppa.notifications.application.DeleteAlertUseCase;
import com.fran.ppa.notifications.application.GetAlertUseCase;
import com.fran.ppa.notifications.application.ListAlertsUseCase;
import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.security.SecurityConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AlertController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AlertControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean CreateAlertUseCase createUseCase;
    @MockitoBean GetAlertUseCase getUseCase;
    @MockitoBean ListAlertsUseCase listUseCase;
    @MockitoBean DeleteAlertUseCase deleteUseCase;

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static PriceAlert alerta() {
        return new PriceAlert(ID, "demo", new BigDecimal("50.00"), AlertDirection.ABOVE, true);
    }

    @Test
    void creaAlertaDevuelve201ConLocation() throws Exception {
        when(createUseCase.create(any())).thenReturn(alerta());

        mvc.perform(post("/api/v1/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdEurMwh\":50.00,\"direction\":\"ABOVE\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/alerts/" + ID));
    }

    @Test
    void consultaAlertaDevuelve200() throws Exception {
        when(getUseCase.get(ID)).thenReturn(alerta());

        mvc.perform(get("/api/v1/alerts/" + ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direction").value("ABOVE"));
    }

    @Test
    void consultaAlertaDevuelve404SiNoExiste() throws Exception {
        when(getUseCase.get(any())).thenThrow(new AlertNotFoundException(ID));

        mvc.perform(get("/api/v1/alerts/" + ID))
                .andExpect(status().isNotFound());
    }

    @Test
    void eliminaAlertaDevuelve204() throws Exception {
        mvc.perform(delete("/api/v1/alerts/" + ID))
                .andExpect(status().isNoContent());
    }

    @Test
    void eliminaAlertaDevuelve404SiNoExiste() throws Exception {
        doThrow(new AlertNotFoundException(ID)).when(deleteUseCase).delete(any());

        mvc.perform(delete("/api/v1/alerts/" + ID))
                .andExpect(status().isNotFound());
    }

    @Test
    void creaAlertaDevuelve400SiFaltaDirection() throws Exception {
        mvc.perform(post("/api/v1/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdEurMwh\":50.00}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void creaAlertaConUmbralNegativoDevuelve201() throws Exception {
        var alertaNegativa = new PriceAlert(ID, "demo", new BigDecimal("-10.00"),
                AlertDirection.BELOW, true);
        when(createUseCase.create(any())).thenReturn(alertaNegativa);

        mvc.perform(post("/api/v1/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdEurMwh\":-10.00,\"direction\":\"BELOW\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void creaAlertaDevuelve400CuandoUmbralTieneMasDeDosDecimales() throws Exception {
        mvc.perform(post("/api/v1/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdEurMwh\":50.125,\"direction\":\"ABOVE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void creaAlertaIgnoraOwnerDelJson() throws Exception {
        when(createUseCase.create(any())).thenReturn(alerta());
        var captor = ArgumentCaptor.forClass(CreateAlertCommand.class);

        mvc.perform(post("/api/v1/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"owner\":\"otro\",\"thresholdEurMwh\":50.00,\"direction\":\"ABOVE\"}"))
                .andExpect(status().isCreated());

        org.mockito.Mockito.verify(createUseCase).create(captor.capture());
        assertThat(captor.getValue().owner()).isEqualTo("demo");
    }

    @Test
    void listaAlertasDevuelvePaginacion() throws Exception {
        when(listUseCase.list(any())).thenReturn(
                new PageResult<>(List.of(alerta()), 0, 20, 1, 1));

        mvc.perform(get("/api/v1/alerts?page=0&size=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }
}
