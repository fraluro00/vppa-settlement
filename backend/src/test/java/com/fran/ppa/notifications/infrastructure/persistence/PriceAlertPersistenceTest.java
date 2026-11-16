package com.fran.ppa.notifications.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import java.math.BigDecimal;
import java.util.UUID;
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
@Import(PriceAlertJpaAdapter.class)
class PriceAlertPersistenceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired PriceAlertJpaAdapter adapter;
    @Autowired PriceAlertJpaRepository jpa;
    @Autowired JdbcTemplate jdbc;

    private static PriceAlert alerta() {
        return new PriceAlert(UUID.randomUUID(), "demo",
                new BigDecimal("50.00"), AlertDirection.ABOVE, true);
    }

    @Test
    void guardaAlertaYLaRecupera() {
        var a = alerta();
        adapter.save(a);

        var found = adapter.findById(a.id()).orElseThrow();
        assertThat(found.id()).isEqualTo(a.id());
        assertThat(found.direction()).isEqualTo(AlertDirection.ABOVE);
        assertThat(found.thresholdEurMwh()).isEqualByComparingTo("50.00");
        assertThat(found.active()).isTrue();
    }

    @Test
    void eliminaAlertaExistente() {
        var a = alerta();
        adapter.save(a);

        adapter.deleteById(a.id());

        assertThat(adapter.findById(a.id())).isEmpty();
    }

    @Test
    void listaPaginadaPorCreatedAtDescendente() {
        var id1 = UUID.randomUUID();
        var id2 = UUID.randomUUID();
        var id3 = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO price_alert (id, owner, threshold_eur_mwh, direction, active, created_at)
            VALUES (?, 'A', 50.00, 'ABOVE', true, now() - interval '2 hours')
            """, id1);
        jdbc.update("""
            INSERT INTO price_alert (id, owner, threshold_eur_mwh, direction, active, created_at)
            VALUES (?, 'B', 60.00, 'BELOW', true, now() - interval '1 hour')
            """, id2);
        jdbc.update("""
            INSERT INTO price_alert (id, owner, threshold_eur_mwh, direction, active, created_at)
            VALUES (?, 'C', 70.00, 'ABOVE', false, now())
            """, id3);

        var result = adapter.findAll(new PageQuery(0, 2));

        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.content()).hasSize(2);
        assertThat(result.content().get(0).owner()).isEqualTo("C");
    }
}
