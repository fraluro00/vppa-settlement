package com.fran.ppa.prices.infrastructure;

import com.fran.ppa.prices.application.FindPricesUseCase;
import com.fran.ppa.prices.application.IngestDailyPricesUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/prices")
@Tag(name = "Prices")
public class PriceController {

    private final FindPricesUseCase findPricesUseCase;
    private final IngestDailyPricesUseCase ingestUseCase;

    public PriceController(FindPricesUseCase findPricesUseCase,
                           IngestDailyPricesUseCase ingestUseCase) {
        this.findPricesUseCase = findPricesUseCase;
        this.ingestUseCase = ingestUseCase;
    }

    @GetMapping
    @Operation(summary = "Consulta precios horarios en un rango de fechas (máx. 31 días)")
    public List<PriceResponse> getPrices(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return findPricesUseCase.find(from, to).stream()
                .map(p -> new PriceResponse(p.hour(), p.priceEurMwh()))
                .toList();
    }

    @PostMapping("/ingest")
    @Operation(summary = "Fuerza la ingesta de precios para una fecha (solo ADMIN desde T9)")
    public IngestResponse ingest(@RequestParam LocalDate date) {
        int hours = ingestUseCase.ingestFor(date);
        return new IngestResponse(date, hours);
    }

    record PriceResponse(OffsetDateTime hour, BigDecimal priceEurMwh) {}

    record IngestResponse(LocalDate date, int hours) {}
}
