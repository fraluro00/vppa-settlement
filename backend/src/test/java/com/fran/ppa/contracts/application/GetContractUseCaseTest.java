package com.fran.ppa.contracts.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetContractUseCaseTest {

    private static PpaContract contrato(UUID id) {
        return new PpaContract(id, "Acme", PpaType.PAY_AS_PRODUCED, Technology.WIND,
                new BigDecimal("40.00"), new BigDecimal("5.00"),
                LocalDate.of(2026, 1, 1), null);
    }

    @Test
    void devuelveContratoExistente() {
        var id = UUID.randomUUID();
        var repo = new StubRepository(id, contrato(id));
        var result = new GetContractUseCase(repo).get(id);
        assertThat(result.id()).isEqualTo(id);
    }

    @Test
    void lanzaResourceNotFoundExceptionSiNoExiste() {
        var repo = new StubRepository(null, null);
        assertThatThrownBy(() -> new GetContractUseCase(repo).get(UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    static class StubRepository implements ContractRepository {
        private final UUID knownId;
        private final PpaContract contract;

        StubRepository(UUID knownId, PpaContract contract) {
            this.knownId = knownId;
            this.contract = contract;
        }

        @Override public PpaContract save(PpaContract c) { return c; }
        @Override public Optional<PpaContract> findById(UUID id) {
            return id.equals(knownId) ? Optional.ofNullable(contract) : Optional.empty();
        }
        @Override public PageResult<PpaContract> findAll(PageQuery q) {
            return new PageResult<>(List.of(), 0, 20, 0, 0);
        }
    }
}
