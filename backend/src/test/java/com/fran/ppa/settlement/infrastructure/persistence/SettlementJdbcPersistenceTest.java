package com.fran.ppa.settlement.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.shared.PageQuery;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Import(SettlementJdbcAdapter.class)
class SettlementJdbcPersistenceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired SettlementJdbcAdapter adapter;
    @Autowired JdbcTemplate jdbc;

    private UUID contratoId;

    @BeforeEach
    void insertarContrato() {
        contratoId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ppa_contract (id, counterparty, type, technology,
                    fixed_price_eur_mwh, capacity_mw, start_date)
                VALUES (?, 'Acme', 'VIRTUAL', 'SOLAR', 50.00, 10.00, '2026-01-01')
                """, contratoId);
    }

    @Test
    void guardaLiquidacionYLaRecupera() {
        var s = settlement(contratoId, YearMonth.of(2026, 11), "240.00", "24.00", 24, 720);

        var guardada = adapter.save(s);

        assertThat(guardada.id()).isEqualTo(s.id());
        assertThat(guardada.amountEur()).isEqualByComparingTo("240.00");

        var page = adapter.findByContractId(contratoId, new PageQuery(0, 20));
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).period()).isEqualTo(YearMonth.of(2026, 11));
        assertThat(page.content().get(0).totalEnergyMwh()).isEqualByComparingTo("24.00");
        assertThat(page.content().get(0).hoursSettled()).isEqualTo(24);
        assertThat(page.content().get(0).expectedHours()).isEqualTo(720);
    }

    @Test
    void upsertActualizaYDevuelveMismoId() {
        var primera = settlement(contratoId, YearMonth.of(2026, 11), "100.00", "10.00", 20, 720);
        var guardada = adapter.save(primera);

        var segunda = settlement(contratoId, YearMonth.of(2026, 11), "250.00", "25.00", 24, 720);
        var actualizada = adapter.save(segunda);

        assertThat(actualizada.id()).isEqualTo(guardada.id());
        assertThat(actualizada.amountEur()).isEqualByComparingTo("250.00");

        var count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM settlement WHERE contract_id = ?", Long.class, contratoId);
        assertThat(count).isOne();
    }

    @Test
    void listaPaginadaPorPeriodDescendente() {
        adapter.save(settlement(contratoId, YearMonth.of(2026, 9),  "100.00", "10.00", 24, 720));
        adapter.save(settlement(contratoId, YearMonth.of(2026, 11), "300.00", "30.00", 24, 720));
        adapter.save(settlement(contratoId, YearMonth.of(2026, 10), "200.00", "20.00", 24, 720));

        var page = adapter.findByContractId(contratoId, new PageQuery(0, 2));

        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.content()).hasSize(2);
        assertThat(page.content().get(0).period()).isEqualTo(YearMonth.of(2026, 11));
        assertThat(page.content().get(1).period()).isEqualTo(YearMonth.of(2026, 10));
    }

    private static Settlement settlement(UUID contractId, YearMonth period, String amount,
                                         String energy, int hoursSettled, int expectedHours) {
        return new Settlement(
                UUID.randomUUID(), contractId, period,
                new BigDecimal(amount), new BigDecimal(energy),
                hoursSettled, expectedHours,
                OffsetDateTime.parse("2026-11-20T10:00:00+01:00"));
    }
}
