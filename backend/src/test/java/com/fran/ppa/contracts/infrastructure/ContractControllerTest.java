package com.fran.ppa.contracts.infrastructure;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.contracts.application.ContractNotFoundException;
import com.fran.ppa.contracts.application.CreateContractUseCase;
import com.fran.ppa.contracts.application.GetContractUseCase;
import com.fran.ppa.contracts.application.ListContractsUseCase;
import com.fran.ppa.contracts.application.UpdateContractUseCase;
import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.security.InMemoryUserConfig;
import com.fran.ppa.shared.security.SecurityConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ContractController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class})
class ContractControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean CreateContractUseCase createUseCase;
    @MockitoBean GetContractUseCase getUseCase;
    @MockitoBean ListContractsUseCase listUseCase;
    @MockitoBean UpdateContractUseCase updateUseCase;

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static final SimpleGrantedAuthority ADMIN = new SimpleGrantedAuthority("ROLE_ADMIN");

    private static PpaContract contrato() {
        return new PpaContract(ID, "Acme", PpaType.VIRTUAL, Technology.SOLAR,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);
    }

    private static final String BODY = """
            {"counterparty":"Acme","type":"VIRTUAL","technology":"SOLAR",
             "fixedPriceEurMwh":50.00,"capacityMw":10.00,"startDate":"2026-01-01"}""";

    @Test
    void creaContratoDevuelve201ConLocationHeader() throws Exception {
        when(createUseCase.create(any())).thenReturn(contrato());

        mvc.perform(post("/api/v1/contracts").with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/contracts/" + ID))
                .andExpect(jsonPath("$.id").value(ID.toString()));
    }

    @Test
    void listaContratosDevuelvePaginacion() throws Exception {
        when(listUseCase.list(any())).thenReturn(
                new PageResult<>(List.of(contrato()), 0, 20, 1, 1));

        mvc.perform(get("/api/v1/contracts?page=0&size=20").with(jwt().authorities(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].counterparty").value("Acme"));
    }

    @Test
    void consultaContratoDevuelve200() throws Exception {
        when(getUseCase.get(ID)).thenReturn(contrato());

        mvc.perform(get("/api/v1/contracts/" + ID).with(jwt().authorities(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.technology").value("SOLAR"));
    }

    @Test
    void consultaContratoDevuelve404SiNoExiste() throws Exception {
        when(getUseCase.get(any())).thenThrow(new ContractNotFoundException(ID));

        mvc.perform(get("/api/v1/contracts/" + ID).with(jwt().authorities(ADMIN)))
                .andExpect(status().isNotFound());
    }

    @Test
    void actualizaContratoDevuelve200() throws Exception {
        when(updateUseCase.update(any(), any())).thenReturn(contrato());

        mvc.perform(put("/api/v1/contracts/" + ID).with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ID.toString()));
    }

    @Test
    void creaContratoDevuelve400SiFaltaUnCampoObligatorio() throws Exception {
        mvc.perform(post("/api/v1/contracts").with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"counterparty\":\"Acme\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listaContratosDevuelve400CuandoSizeEs101() throws Exception {
        mvc.perform(get("/api/v1/contracts?page=0&size=101").with(jwt().authorities(ADMIN)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void creaContratoDevuelve400CuandoPrecioTieneMasDeDosDecimales() throws Exception {
        mvc.perform(post("/api/v1/contracts").with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"counterparty":"Acme","type":"VIRTUAL","technology":"SOLAR",
                             "fixedPriceEurMwh":50.125,"capacityMw":10.00,"startDate":"2026-01-01"}
                            """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void erroresDeValidacionIncluyenArrayDeErroresPorCampo() throws Exception {
        mvc.perform(post("/api/v1/contracts").with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"counterparty\":\"Acme\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors[0].field").exists())
                .andExpect(jsonPath("$.errors[0].message").exists());
    }

    // ── Tamaño de la contraparte (VARCHAR(120)) ───────────────────────────────

    private static String bodyConContraparte(String contraparte) {
        return BODY.replace("\"counterparty\":\"Acme\"", "\"counterparty\":\"" + contraparte + "\"");
    }

    @Test
    void creaContratoDevuelve400SiLaContraparteSupera120Caracteres() throws Exception {
        mvc.perform(post("/api/v1/contracts").with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyConContraparte("a".repeat(121))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("counterparty"))
                .andExpect(jsonPath("$.errors[0].message").value("no puede superar 120 caracteres"));
    }

    @Test
    void creaContratoAceptaUnaContraparteDeExactamente120Caracteres() throws Exception {
        when(createUseCase.create(any())).thenReturn(contrato());

        mvc.perform(post("/api/v1/contracts").with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyConContraparte("a".repeat(120))))
                .andExpect(status().isCreated());
    }

    @Test
    void laContraparteSeLimitaPorCaracteresNoPorBytes() throws Exception {
        // La columna es VARCHAR(120): 120 caracteres con acentos (240 bytes) caben en la base.
        when(createUseCase.create(any())).thenReturn(contrato());

        mvc.perform(post("/api/v1/contracts").with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyConContraparte("é".repeat(120))))
                .andExpect(status().isCreated());
    }

    @Test
    void actualizaContratoDevuelve400SiLaContraparteSupera120Caracteres() throws Exception {
        mvc.perform(put("/api/v1/contracts/" + ID).with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyConContraparte("a".repeat(121))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("counterparty"));
    }

    @Test
    void actualizaContratoAceptaUnaContraparteDeExactamente120Caracteres() throws Exception {
        when(updateUseCase.update(any(), any())).thenReturn(contrato());

        mvc.perform(put("/api/v1/contracts/" + ID).with(jwt().authorities(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyConContraparte("a".repeat(120))))
                .andExpect(status().isOk());
    }
}
