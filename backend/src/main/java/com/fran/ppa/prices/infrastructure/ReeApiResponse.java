package com.fran.ppa.prices.infrastructure;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
record ReeApiResponse(List<Widget> included) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Widget(String id, Attributes attributes) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Attributes(List<ReeValue> values) {}
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ReeValue(BigDecimal value, OffsetDateTime datetime) {}
}
