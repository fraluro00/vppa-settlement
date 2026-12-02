package com.fran.ppa.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeleteAlertUseCaseTest {

    private static PriceAlert alerta(UUID id, String owner) {
        return new PriceAlert(id, owner, new BigDecimal("50.00"), AlertDirection.ABOVE, true);
    }

    @Test
    void eliminaAlertaDePropioOwner() {
        var id = UUID.randomUUID();
        var repo = new TrackingRepository(id, alerta(id, "viewer"));

        new DeleteAlertUseCase(repo).delete(id, "viewer");

        assertThat(repo.deletedIds).containsExactly(id);
    }

    @Test
    void lanzaAlertNotFoundSiNoExiste() {
        var repo = new TrackingRepository(null, null);

        assertThatThrownBy(() -> new DeleteAlertUseCase(repo).delete(UUID.randomUUID(), "viewer"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void borraAlertaDeOtroOwnerLanzaAlertNotFoundException() {
        var id = UUID.randomUUID();
        var repo = new TrackingRepository(id, alerta(id, "admin"));

        assertThatThrownBy(() -> new DeleteAlertUseCase(repo).delete(id, "viewer"))
                .isInstanceOf(AlertNotFoundException.class);

        assertThat(repo.deletedIds).isEmpty();
    }

    static class TrackingRepository implements AlertRepository {
        private final UUID knownId;
        private final PriceAlert known;
        final List<UUID> deletedIds = new ArrayList<>();

        TrackingRepository(UUID knownId, PriceAlert known) {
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
        @Override public void deleteById(UUID id) { deletedIds.add(id); }
        @Override public List<PriceAlert> findAllActive() { return List.of(); }
        @Override public long countByOwner(String owner) { return 0; }
    }
}
