package com.fran.ppa.contracts.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import com.fran.ppa.shared.PageQuery;
import java.math.BigDecimal;
import java.time.LocalDate;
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
import jakarta.persistence.EntityManager;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Import(PpaContractJpaAdapter.class)
class PpaContractPersistenceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired PpaContractJpaAdapter adapter;
    @Autowired PpaContractJpaRepository jpa;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;

    private static PpaContract contrato() {
        return new PpaContract(UUID.randomUUID(), "Acme", PpaType.VIRTUAL, Technology.SOLAR,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);
    }

    @Test
    void guardaContratoYLoRecupera() {
        var c = contrato();
        adapter.save(c);

        var found = adapter.findById(c.id()).orElseThrow();
        assertThat(found.id()).isEqualTo(c.id());
        assertThat(found.counterparty()).isEqualTo("Acme");
        assertThat(found.technology()).isEqualTo(Technology.SOLAR);
        assertThat(found.fixedPriceEurMwh()).isEqualByComparingTo("50.00");
    }

    @Test
    void actualizaContratoSinPerderCreatedAt() {
        var c = contrato();
        adapter.save(c);
        em.flush();
        em.clear();

        // Leer created_at de la BD
        var createdAtOriginal = jpa.findById(c.id()).orElseThrow().getCreatedAt();
        assertThat(createdAtOriginal).isNotNull();

        // Actualizar
        var updated = new PpaContract(c.id(), "Nuevo", PpaType.PAY_AS_PRODUCED, Technology.WIND,
                new BigDecimal("60.00"), new BigDecimal("20.00"),
                LocalDate.of(2026, 2, 1), null);
        adapter.save(updated);
        em.flush();
        em.clear();

        var createdAtDespues = jpa.findById(c.id()).orElseThrow().getCreatedAt();
        assertThat(createdAtDespues).isAtSameInstantAs(createdAtOriginal);
    }

    @Test
    void listaPaginadaPorCreatedAtDescendente() {
        // Insertar con created_at explícito para que tengan timestamps distintos
        var id1 = UUID.randomUUID();
        var id2 = UUID.randomUUID();
        var id3 = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO ppa_contract (id, counterparty, type, technology,
                fixed_price_eur_mwh, capacity_mw, start_date, created_at)
            VALUES (?, 'A', 'VIRTUAL', 'SOLAR', 50.00, 10.00, '2026-01-01', now() - interval '2 hours')
            """, id1);
        jdbc.update("""
            INSERT INTO ppa_contract (id, counterparty, type, technology,
                fixed_price_eur_mwh, capacity_mw, start_date, created_at)
            VALUES (?, 'B', 'VIRTUAL', 'WIND', 50.00, 10.00, '2026-01-01', now() - interval '1 hour')
            """, id2);
        jdbc.update("""
            INSERT INTO ppa_contract (id, counterparty, type, technology,
                fixed_price_eur_mwh, capacity_mw, start_date, created_at)
            VALUES (?, 'C', 'PAY_AS_PRODUCED', 'SOLAR', 50.00, 10.00, '2026-01-01', now())
            """, id3);

        var result = adapter.findAll(new PageQuery(0, 2));

        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.content()).hasSize(2);
        // El primer elemento es el más reciente (C)
        assertThat(result.content().get(0).counterparty()).isEqualTo("C");
    }
}
