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
    @Autowired jakarta.persistence.EntityManager entityManager;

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
    void borrarAlertaEliminaSusNotificaciones() {
        var a = alerta();
        adapter.save(a);
        entityManager.flush();
        jdbc.update("""
                INSERT INTO alert_notification (id, alert_id, owner, hour, price_eur_mwh, direction)
                VALUES (?, ?, 'demo', now(), 60.00, 'ABOVE')
                """, UUID.randomUUID(), a.id());

        adapter.deleteById(a.id());
        entityManager.flush();

        var count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM alert_notification WHERE alert_id = ?",
                Long.class, a.id());
        assertThat(count).isZero();
    }

    @Test
    void findByOwnerDevuelveSoloLasDelOwner() {
        jdbc.update("""
            INSERT INTO price_alert (id, owner, threshold_eur_mwh, direction, active)
            VALUES (?, 'alice', 50.00, 'ABOVE', true)
            """, UUID.randomUUID());
        jdbc.update("""
            INSERT INTO price_alert (id, owner, threshold_eur_mwh, direction, active)
            VALUES (?, 'alice', 60.00, 'BELOW', true)
            """, UUID.randomUUID());
        jdbc.update("""
            INSERT INTO price_alert (id, owner, threshold_eur_mwh, direction, active)
            VALUES (?, 'bob', 70.00, 'ABOVE', true)
            """, UUID.randomUUID());

        var result = adapter.findByOwner("alice", new PageQuery(0, 20));

        assertThat(result.totalElements()).isEqualTo(2);
        assertThat(result.content()).allMatch(a -> "alice".equals(a.owner()));
    }

    @Test
    void cuentaLasAlertasDeCadaPropietario() {
        adapter.save(new PriceAlert(UUID.randomUUID(), "contador-a", new BigDecimal("10"), AlertDirection.ABOVE, true));
        adapter.save(new PriceAlert(UUID.randomUUID(), "contador-a", new BigDecimal("20"), AlertDirection.BELOW, false));
        adapter.save(new PriceAlert(UUID.randomUUID(), "contador-b", new BigDecimal("30"), AlertDirection.ABOVE, true));

        assertThat(adapter.countByOwner("contador-a")).isEqualTo(2); // activas o no
        assertThat(adapter.countByOwner("contador-b")).isEqualTo(1);
        assertThat(adapter.countByOwner("nadie")).isZero();
    }
}
