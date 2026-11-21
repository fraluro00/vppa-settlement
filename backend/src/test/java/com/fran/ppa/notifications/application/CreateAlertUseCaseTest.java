package com.fran.ppa.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CreateAlertUseCaseTest {

    @Test
    void guardaAlertaConActiveTrueYDevuelveIdGenerado() {
        var repo = new StubRepository();
        var cmd = new CreateAlertCommand("demo", new BigDecimal("50.00"), AlertDirection.ABOVE);

        var result = new CreateAlertUseCase(repo).create(cmd);

        assertThat(result.id()).isNotNull();
        assertThat(result.active()).isTrue();
        assertThat(result.owner()).isEqualTo("demo");
        assertThat(repo.saved).isEqualTo(result);
    }

    static class StubRepository implements AlertRepository {
        PriceAlert saved;

        @Override
        public PriceAlert save(PriceAlert alert) {
            this.saved = alert;
            return alert;
        }

        @Override public Optional<PriceAlert> findById(UUID id) { return Optional.empty(); }
        @Override public PageResult<PriceAlert> findByOwner(String owner, PageQuery q) {
            return new PageResult<>(List.of(), 0, 20, 0, 0);
        }
        @Override public void deleteById(UUID id) {}
        @Override public List<PriceAlert> findAllActive() { return List.of(); }
    }
}
