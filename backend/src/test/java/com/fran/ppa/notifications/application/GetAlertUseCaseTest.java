package com.fran.ppa.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetAlertUseCaseTest {

    private static PriceAlert alerta(UUID id, String owner) {
        return new PriceAlert(id, owner, new BigDecimal("50.00"), AlertDirection.ABOVE, true);
    }

    @Test
    void devuelveAlertaCuandoExisteYEsDelOwner() {
        var id = UUID.randomUUID();
        var repo = new StubRepository(id, alerta(id, "alice"));

        var result = new GetAlertUseCase(repo).get(id, "alice");

        assertThat(result.id()).isEqualTo(id);
        assertThat(result.owner()).isEqualTo("alice");
    }

    @Test
    void lanzaAlertNotFoundSiNoExiste() {
        var repo = new StubRepository(null, null);

        assertThatThrownBy(() -> new GetAlertUseCase(repo).get(UUID.randomUUID(), "alice"))
                .isInstanceOf(AlertNotFoundException.class);
    }

    @Test
    void lanzaAlertNotFoundSiEsDeOtroOwner() {
        var id = UUID.randomUUID();
        var repo = new StubRepository(id, alerta(id, "admin"));

        assertThatThrownBy(() -> new GetAlertUseCase(repo).get(id, "alice"))
                .isInstanceOf(AlertNotFoundException.class);
    }

    static class StubRepository implements AlertRepository {
        private final UUID knownId;
        private final PriceAlert known;

        StubRepository(UUID knownId, PriceAlert known) {
            this.knownId = knownId;
            this.known = known;
        }

        @Override public PriceAlert save(PriceAlert a) { return a; }
        @Override public Optional<PriceAlert> findById(UUID id) {
            return id.equals(knownId) ? Optional.ofNullable(known) : Optional.empty();
        }
        @Override public PageResult<PriceAlert> findByOwner(String owner, PageQuery q) {
            return new PageResult<>(List.of(), 0, 20, 0, 0);
        }
        @Override public void deleteById(UUID id) {}
        @Override public List<PriceAlert> findAllActive() { return List.of(); }
        @Override public long countByOwner(String owner) { return 0; }
    }
}
