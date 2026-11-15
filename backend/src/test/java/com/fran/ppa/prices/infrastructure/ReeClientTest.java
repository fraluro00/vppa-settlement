package com.fran.ppa.prices.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fran.ppa.prices.domain.HourlyPrice;
import com.fran.ppa.prices.domain.PriceSourceUnavailableException;
import com.fran.ppa.prices.infrastructure.ReeApiResponse.ReeValue;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ReeClientTest {

    private static final String BASE_URL = "https://apidatos.ree.es";

    private final RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
    private MockRestServiceServer server;
    private ReeClient ree;

    @BeforeEach
    void setUp() {
        server = MockRestServiceServer.bindTo(builder).build();
        ree = new ReeClient(builder.build());
    }

    private String fixture(String name) throws Exception {
        return new String(
                getClass().getResourceAsStream("/ree/" + name).readAllBytes(),
                StandardCharsets.UTF_8);
    }

    @Test
    void mapeaDiaNormalDe96CuartosA24PreciosHorarios() throws Exception {
        String json = fixture("precios-ejemplo.json");
        server.expect(requestTo(Matchers.containsString("precios-mercados-tiempo-real")))
              .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<HourlyPrice> precios = ree.fetchDayAheadPrices(LocalDate.of(2026, 11, 10));

        assertThat(precios).hasSize(24);
        // Media HALF_EVEN de los 4 cuartos 00:xx (184, 179.14, 172.5, 171.23) = 176.72
        assertThat(precios.get(0).hour())
                .isEqualTo(OffsetDateTime.parse("2026-11-10T00:00:00+01:00"));
        assertThat(precios.get(0).priceEurMwh()).isEqualByComparingTo("176.72");
        // Horas consecutivas con un paso de 1h
        for (int i = 1; i < precios.size(); i++) {
            assertThat(precios.get(i).hour())
                    .isEqualTo(precios.get(i - 1).hour().plusHours(1));
        }
    }

    @Test
    void mapeaCambioDeHoraEnPrimaveraA23Precios() throws Exception {
        String json = fixture("precios-dst-primavera.json");
        server.expect(requestTo(Matchers.containsString("precios-mercados-tiempo-real")))
              .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<HourlyPrice> precios = ree.fetchDayAheadPrices(LocalDate.of(2026, 3, 29));

        assertThat(precios).hasSize(23);
        // La hora 02:00 local no existe en el cambio de hora de primavera
        boolean tiene02 = precios.stream().anyMatch(p ->
                p.hour().getHour() == 2
                && p.hour().toLocalDate().equals(LocalDate.of(2026, 3, 29)));
        assertThat(tiene02).isFalse();
    }

    @Test
    void mapeaCambioDeHoraEnOtonoA25PreciosConDosFilasPara02LocalesDistintas() throws Exception {
        String json = fixture("precios-dst-otono.json");
        server.expect(requestTo(Matchers.containsString("precios-mercados-tiempo-real")))
              .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<HourlyPrice> precios = ree.fetchDayAheadPrices(LocalDate.of(2026, 10, 25));

        assertThat(precios).hasSize(25);
        OffsetDateTime hora02Verano = OffsetDateTime.parse("2026-10-25T02:00:00+02:00");
        OffsetDateTime hora02Invierno = OffsetDateTime.parse("2026-10-25T02:00:00+01:00");
        HourlyPrice p02v = precios.stream().filter(p -> p.hour().isEqual(hora02Verano)).findFirst().orElseThrow();
        HourlyPrice p02i = precios.stream().filter(p -> p.hour().isEqual(hora02Invierno)).findFirst().orElseThrow();
        // Media cuartos +02:00: (154.94+154.68+154+142.45)/4 = 151.52
        assertThat(p02v.priceEurMwh()).isEqualByComparingTo("151.52");
        // Media cuartos +01:00: (142.23+139.6+130.59+120.6)/4 = 133.26
        assertThat(p02i.priceEurMwh()).isEqualByComparingTo("133.26");
        assertThat(p02v.hour().getOffset()).isNotEqualTo(p02i.hour().getOffset());
    }

    @Test
    void error5xxLanzaPriceSourceUnavailable() {
        server.expect(requestTo(Matchers.containsString("precios-mercados-tiempo-real")))
              .andRespond(withServerError());

        assertThatThrownBy(() -> ree.fetchDayAheadPrices(LocalDate.of(2026, 11, 10)))
                .isInstanceOf(PriceSourceUnavailableException.class);
    }

    @Test
    void jsonInesperadoLanzaPriceSourceUnavailable() {
        server.expect(requestTo(Matchers.containsString("precios-mercados-tiempo-real")))
              .andRespond(withSuccess("{\"data\":{}}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> ree.fetchDayAheadPrices(LocalDate.of(2026, 11, 10)))
                .isInstanceOf(PriceSourceUnavailableException.class);
    }

    @Test
    void agregaCuatroCuartosHorariosConMediaHalfEven() {
        var quarters = List.of(
                new ReeValue(new BigDecimal("184.00"), OffsetDateTime.parse("2026-11-10T00:00:00+01:00")),
                new ReeValue(new BigDecimal("179.14"), OffsetDateTime.parse("2026-11-10T00:15:00+01:00")),
                new ReeValue(new BigDecimal("172.50"), OffsetDateTime.parse("2026-11-10T00:30:00+01:00")),
                new ReeValue(new BigDecimal("171.23"), OffsetDateTime.parse("2026-11-10T00:45:00+01:00"))
        );
        List<HourlyPrice> result = ReeClient.aggregateToHourly(quarters);
        assertThat(result).hasSize(1);
        assertThat(result.get(0).hour()).isEqualTo(OffsetDateTime.parse("2026-11-10T00:00:00+01:00"));
        assertThat(result.get(0).priceEurMwh()).isEqualByComparingTo("176.72");
    }

    @Test
    void normalizaFechaEnUTCAOffsetPeninsular() {
        // 07:30Z = 08:30 Madrid (nov, +01:00) → trunca a 08:00+01:00
        var quarters = List.of(
                new ReeValue(new BigDecimal("100.00"), OffsetDateTime.parse("2026-11-10T07:30:00Z"))
        );
        List<HourlyPrice> result = ReeClient.aggregateToHourly(quarters);
        assertThat(result).hasSize(1);
        assertThat(result.get(0).hour())
                .isEqualTo(OffsetDateTime.parse("2026-11-10T08:00:00+01:00"));
    }

    @Test
    void timeoutLanzaPriceSourceUnavailable() {
        server.expect(requestTo(Matchers.containsString("precios-mercados-tiempo-real")))
              .andRespond(request -> { throw new SocketTimeoutException("simulated timeout"); });

        assertThatThrownBy(() -> ree.fetchDayAheadPrices(LocalDate.of(2026, 11, 10)))
                .isInstanceOf(PriceSourceUnavailableException.class);
    }
}
