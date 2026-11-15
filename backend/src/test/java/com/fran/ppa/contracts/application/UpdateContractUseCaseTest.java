package com.fran.ppa.contracts.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.error.ResourceNotFoundException;
import com.fran.ppa.shared.events.ContractCreated;
import com.fran.ppa.shared.events.ContractUpdated;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UpdateContractUseCaseTest {

    private static final Clock RELOJ = Clock.fixed(
            Instant.parse("2026-11-15T10:00:00Z"), ZoneId.of("Europe/Madrid"));

    private static PpaContract contratoExistente(UUID id) {
        return new PpaContract(id, "Viejo", PpaType.VIRTUAL, Technology.SOLAR,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);
    }

    @Test
    void actualizaCamposYPublicaContractUpdated() {
        var id = UUID.randomUUID();
        var repo = new StubRepository(id, contratoExistente(id));
        var publisher = new RecordingPublisher();
        var cmd = new UpdateContractCommand("Nuevo", PpaType.PAY_AS_PRODUCED, Technology.WIND,
                new BigDecimal("60.00"), new BigDecimal("20.00"),
                LocalDate.of(2026, 2, 1), null);

        var result = new UpdateContractUseCase(repo, publisher, RELOJ).update(id, cmd);

        assertThat(result.counterparty()).isEqualTo("Nuevo");
        assertThat(result.technology()).isEqualTo(Technology.WIND);
        assertThat(publisher.updated).hasSize(1);
        assertThat(publisher.updated.get(0).eventType()).isEqualTo("ContractUpdated");
    }

    @Test
    void lanzaResourceNotFoundSiElContratoNoExiste() {
        var repo = new StubRepository(null, null);
        var cmd = new UpdateContractCommand("X", PpaType.VIRTUAL, Technology.SOLAR,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);
        assertThatThrownBy(() ->
                new UpdateContractUseCase(repo, new RecordingPublisher(), RELOJ)
                        .update(UUID.randomUUID(), cmd))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    static class StubRepository implements ContractRepository {
        private final UUID knownId;
        private final PpaContract existing;

        StubRepository(UUID knownId, PpaContract existing) {
            this.knownId = knownId;
            this.existing = existing;
        }

        @Override public PpaContract save(PpaContract c) { return c; }
        @Override public Optional<PpaContract> findById(UUID id) {
            return id.equals(knownId) ? Optional.ofNullable(existing) : Optional.empty();
        }
        @Override public PageResult<PpaContract> findAll(PageQuery q) {
            return new PageResult<>(List.of(), 0, 20, 0, 0);
        }
    }

    static class RecordingPublisher implements ContractEventPublisher {
        final List<ContractCreated> created = new ArrayList<>();
        final List<ContractUpdated> updated = new ArrayList<>();
        @Override public void publish(ContractCreated e) { created.add(e); }
        @Override public void publish(ContractUpdated e) { updated.add(e); }
    }
}
