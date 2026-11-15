package com.fran.ppa.contracts.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.contracts.domain.ContractValidationException;
import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.events.ContractCreated;
import com.fran.ppa.shared.events.ContractUpdated;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CreateContractUseCaseTest {

    private static final Clock RELOJ = Clock.fixed(
            Instant.parse("2026-11-15T10:00:00Z"), ZoneId.of("Europe/Madrid"));

    private static CreateContractCommand comando() {
        return new CreateContractCommand("Iberdrola", PpaType.VIRTUAL, Technology.SOLAR,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);
    }

    @Test
    void guardaYPublicaContractCreatedEnElCaminoFeliz() {
        var repo = new StubRepository();
        var publisher = new RecordingPublisher();
        new CreateContractUseCase(repo, publisher, RELOJ).create(comando());

        assertThat(repo.saved).isNotNull();
        assertThat(publisher.created).hasSize(1);
        assertThat(publisher.created.get(0).contractId()).isEqualTo(repo.saved.id());
    }

    @Test
    void lanzaContractValidationExceptionSiElPrecioEsNegativo() {
        var cmd = new CreateContractCommand("Acme", PpaType.VIRTUAL, Technology.WIND,
                new BigDecimal("-1.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);
        assertThatThrownBy(() ->
                new CreateContractUseCase(new StubRepository(), new RecordingPublisher(), RELOJ).create(cmd))
                .isInstanceOf(ContractValidationException.class);
    }

    @Test
    void publicaEventoConMetadatosObligatorios() {
        var publisher = new RecordingPublisher();
        new CreateContractUseCase(new StubRepository(), publisher, RELOJ).create(comando());

        var event = publisher.created.get(0);
        assertThat(event.eventId()).isNotNull();
        assertThat(event.eventType()).isEqualTo("ContractCreated");
        assertThat(event.version()).isEqualTo(1);
        assertThat(event.occurredAt()).isEqualTo(OffsetDateTime.now(RELOJ));
    }

    // ── Dobles de prueba ──────────────────────────────────────────────────────

    static class StubRepository implements ContractRepository {
        PpaContract saved;

        @Override
        public PpaContract save(PpaContract contract) {
            this.saved = contract;
            return contract;
        }

        @Override public Optional<PpaContract> findById(UUID id) { return Optional.empty(); }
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
