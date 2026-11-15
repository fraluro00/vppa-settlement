package com.fran.ppa.prices.infrastructure;

import com.fran.ppa.prices.domain.HourlyPrice;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Cliente de la REData API de Red Eléctrica (https://apidatos.ree.es), sin token.
 * Widget: mercados/precios-mercados-tiempo-real.
 */
@Component
public class ReeClient {

    private final RestClient restClient;

    public ReeClient(RestClient.Builder builder, @Value("${app.ree.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    /** TODO (días 3-5): llamar al widget, mapear la respuesta JSON y devolver los 24 precios del día. */
    public List<HourlyPrice> fetchDayAheadPrices(LocalDate day) {
        throw new UnsupportedOperationException("Pendiente de implementar");
    }
}
