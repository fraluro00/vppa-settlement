package com.fran.ppa.prices.infrastructure;

import com.fran.ppa.prices.application.PriceSource;
import com.fran.ppa.prices.domain.HourlyPrice;
import com.fran.ppa.prices.domain.PriceSourceUnavailableException;
import com.fran.ppa.prices.infrastructure.ReeApiResponse.ReeValue;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cliente de la REData API de Red Eléctrica (https://apidatos.ree.es), sin token.
 * Widget: mercados/precios-mercados-tiempo-real, id 600 (Precio mercado spot).
 * Desde oct-2025 la API devuelve 96 cuartos horarios por día; se agregan a 24 (o 23/25 en DST)
 * precios horarios mediante la media de los 4 cuartos de cada hora.
 */
@Component
public class ReeClient implements PriceSource {

    private static final DateTimeFormatter API_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final String SPOT_WIDGET_ID = "600";

    private final RestClient restClient;

    @Autowired
    public ReeClient(RestClient.Builder builder,
                     @Value("${app.ree.base-url}") String baseUrl,
                     @Value("${app.ree.connect-timeout}") Duration connectTimeout,
                     @Value("${app.ree.read-timeout}") Duration readTimeout) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        this.restClient = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    // Package-private: sólo para tests con MockRestServiceServer pre-enlazado.
    ReeClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public List<HourlyPrice> fetchDayAheadPrices(LocalDate day) {
        String start = day.atStartOfDay().format(API_FORMAT);
        String end = day.atTime(23, 59).format(API_FORMAT);
        try {
            ReeApiResponse response = restClient.get()
                    .uri(uri -> uri.path("/es/datos/mercados/precios-mercados-tiempo-real")
                            .queryParam("start_date", start)
                            .queryParam("end_date", end)
                            // La API devuelve cuartos horarios (96/día) con cualquier time_trunc;
                            // si algún día devolviera horas, mean() de 1 elemento sigue siendo correcto.
                            .queryParam("time_trunc", "hour")
                            .build())
                    .retrieve()
                    .body(ReeApiResponse.class);
            return mapAndAggregate(response, day);
        } catch (RestClientException e) {
            throw new PriceSourceUnavailableException(
                    "No se pudieron obtener precios de REE para " + day, e);
        }
    }

    private List<HourlyPrice> mapAndAggregate(ReeApiResponse response, LocalDate day) {
        if (response == null || response.included() == null) {
            throw new PriceSourceUnavailableException(
                    "Respuesta inesperada de REE para " + day + ": sin campo 'included'");
        }
        var widget = response.included().stream()
                .filter(w -> SPOT_WIDGET_ID.equals(w.id()))
                .findFirst()
                .orElseThrow(() -> new PriceSourceUnavailableException(
                        "Widget '" + SPOT_WIDGET_ID + "' no encontrado en respuesta de REE para " + day));
        var values = widget.attributes() != null ? widget.attributes().values() : null;
        if (values == null || values.isEmpty()) {
            throw new PriceSourceUnavailableException(
                    "Sin valores en el widget spot de REE para " + day);
        }
        return aggregateToHourly(values);
    }

    static List<HourlyPrice> aggregateToHourly(List<ReeValue> quarters) {
        var byHour = new LinkedHashMap<OffsetDateTime, List<BigDecimal>>();
        for (var v : quarters) {
            var hour = v.datetime()
                    .atZoneSameInstant(MADRID)
                    .toOffsetDateTime()
                    .truncatedTo(ChronoUnit.HOURS);
            byHour.computeIfAbsent(hour, h -> new ArrayList<>()).add(v.value());
        }
        return byHour.entrySet().stream()
                .map(e -> new HourlyPrice(e.getKey(), mean(e.getValue())))
                .sorted(Comparator.comparing(HourlyPrice::hour))
                .toList();
    }

    private static BigDecimal mean(List<BigDecimal> xs) {
        return xs.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(xs.size()), 2, RoundingMode.HALF_EVEN);
    }
}
