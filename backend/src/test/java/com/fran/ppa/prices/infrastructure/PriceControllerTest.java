package com.fran.ppa.prices.infrastructure;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.prices.application.FindPricesUseCase;
import com.fran.ppa.prices.application.IngestDailyPricesUseCase;
import com.fran.ppa.prices.application.InvalidDateRangeException;
import com.fran.ppa.prices.domain.HourlyPrice;
import com.fran.ppa.prices.domain.PriceSourceUnavailableException;
import com.fran.ppa.shared.security.InMemoryUserConfig;
import com.fran.ppa.shared.security.SecurityConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PriceController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class})
class PriceControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean FindPricesUseCase findPricesUseCase;
    @MockitoBean IngestDailyPricesUseCase ingestUseCase;

    private static final SimpleGrantedAuthority ADMIN = new SimpleGrantedAuthority("ROLE_ADMIN");

    @Test
    void devuelveListaDePreciosParaRangoValido() throws Exception {
        var precios = List.of(
                new HourlyPrice(OffsetDateTime.parse("2026-11-10T00:00:00+01:00"), new BigDecimal("100.00")),
                new HourlyPrice(OffsetDateTime.parse("2026-11-10T01:00:00+01:00"), new BigDecimal("110.50")));
        when(findPricesUseCase.find(any(), any())).thenReturn(precios);

        mvc.perform(get("/api/v1/prices?from=2026-11-10&to=2026-11-10").with(jwt().authorities(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].priceEurMwh").value(100.00));
    }

    @Test
    void devuelve400CuandoElRangoSuperaLos31Dias() throws Exception {
        when(findPricesUseCase.find(any(), any()))
                .thenThrow(new InvalidDateRangeException("El rango no puede superar 31 días"));

        mvc.perform(get("/api/v1/prices?from=2026-10-01&to=2026-11-10").with(jwt().authorities(ADMIN)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void devuelve400CuandoToEsAnteriorAFrom() throws Exception {
        when(findPricesUseCase.find(any(), any()))
                .thenThrow(new InvalidDateRangeException("'to' no puede ser anterior a 'from'"));

        mvc.perform(get("/api/v1/prices?from=2026-11-10&to=2026-11-01").with(jwt().authorities(ADMIN)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ingestDevuelve200ConFechaYHoras() throws Exception {
        when(ingestUseCase.ingestFor(LocalDate.of(2026, 11, 10))).thenReturn(24);

        mvc.perform(post("/api/v1/prices/ingest?date=2026-11-10").with(jwt().authorities(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-11-10"))
                .andExpect(jsonPath("$.hours").value(24));
    }

    @Test
    void ingestDevuelve503CuandoFallaREE() throws Exception {
        doThrow(new PriceSourceUnavailableException("sin conexión"))
                .when(ingestUseCase).ingestFor(any());

        mvc.perform(post("/api/v1/prices/ingest?date=2026-11-10").with(jwt().authorities(ADMIN)))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void devuelve400CuandoFaltaElParametroFrom() throws Exception {
        mvc.perform(get("/api/v1/prices?to=2026-11-10").with(jwt().authorities(ADMIN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void devuelve400CuandoFromNoEsUnaFechaValida() throws Exception {
        mvc.perform(get("/api/v1/prices?from=abc&to=2026-11-10").with(jwt().authorities(ADMIN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").exists());
    }
}
