package com.fran.ppa.settlement.infrastructure;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.settlement.application.ListSettlementsUseCase;
import com.fran.ppa.settlement.application.NoSettlementPricesException;
import com.fran.ppa.settlement.application.RunSettlementUseCase;
import com.fran.ppa.settlement.application.RunSettlementUseCase.RunResult;
import com.fran.ppa.settlement.application.RunSettlementUseCase.SkippedItem;
import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.security.InMemoryUserConfig;
import com.fran.ppa.shared.security.SecurityConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SettlementController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class})
class SettlementControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean RunSettlementUseCase runUseCase;
    @MockitoBean ListSettlementsUseCase listUseCase;

    private static final UUID CONTRATO_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final SimpleGrantedAuthority ADMIN = new SimpleGrantedAuthority("ROLE_ADMIN");

    private static Settlement settlement() {
        return new Settlement(
                UUID.fromString("00000000-0000-0000-0000-00000000aaaa"),
                CONTRATO_ID, YearMonth.of(2026, 11),
                new BigDecimal("240.00"), new BigDecimal("24.00"),
                24, 720,
                OffsetDateTime.parse("2026-11-20T10:00:00+01:00"));
    }

    @Test
    void runDevuelve200ConLiquidaciones() throws Exception {
        var settled = List.of(settlement());
        var skipped = List.<SkippedItem>of(new SkippedItem(UUID.randomUUID(), "contrato no activo en el período"));
        when(runUseCase.run(eq(YearMonth.of(2026, 11))))
                .thenReturn(new RunResult(YearMonth.of(2026, 11), settled, skipped));

        mvc.perform(post("/api/v1/settlements/run?period=2026-11").with(jwt().authorities(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("2026-11"))
                .andExpect(jsonPath("$.settled.length()").value(1))
                .andExpect(jsonPath("$.settled[0].amountEur").value(240.00))
                .andExpect(jsonPath("$.settled[0].complete").value(false))
                .andExpect(jsonPath("$.skipped.length()").value(1))
                .andExpect(jsonPath("$.skipped[0].reason").value("contrato no activo en el período"));
    }

    @Test
    void runDevuelve409SiNoHayPrecios() throws Exception {
        when(runUseCase.run(any())).thenThrow(new NoSettlementPricesException(YearMonth.of(2026, 11)));

        mvc.perform(post("/api/v1/settlements/run?period=2026-11").with(jwt().authorities(ADMIN)))
                .andExpect(status().isConflict());
    }

    @Test
    void runDevuelve400SiPeriodoInvalido() throws Exception {
        mvc.perform(post("/api/v1/settlements/run?period=foo").with(jwt().authorities(ADMIN)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listaLiquidacionesPaginadas() throws Exception {
        var page = new PageResult<>(List.of(settlement()), 0, 20, 1L, 1);
        when(listUseCase.list(eq(CONTRATO_ID), any())).thenReturn(page);

        mvc.perform(get("/api/v1/settlements?contractId=" + CONTRATO_ID + "&page=0&size=20")
                        .with(jwt().authorities(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].contractId").value(CONTRATO_ID.toString()))
                .andExpect(jsonPath("$.content[0].amountEur").value(240.00))
                .andExpect(jsonPath("$.content[0].period").value("2026-11"));
    }
}
