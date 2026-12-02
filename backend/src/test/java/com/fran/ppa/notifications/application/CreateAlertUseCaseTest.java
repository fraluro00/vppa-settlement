package com.fran.ppa.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.error.ConflictException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class CreateAlertUseCaseTest {

    private static CreateAlertCommand comando(String owner) {
        return new CreateAlertCommand(owner, new BigDecimal("50.00"), AlertDirection.ABOVE);
    }

    @Test
    void guardaAlertaConActiveTrueYDevuelveIdGenerado() {
        var repo = new StubRepository();

        var result = new CreateAlertUseCase(repo).create(comando("demo"));

        assertThat(result.id()).isNotNull();
        assertThat(result.active()).isTrue();
        assertThat(result.owner()).isEqualTo("demo");
        assertThat(repo.alerts).containsExactly(result);
    }

    @Test
    void permiteCrearHastaElMaximoDeAlertasPorUsuario() {
        var repo = new StubRepository();
        var useCase = new CreateAlertUseCase(repo);
        for (int i = 0; i < CreateAlertUseCase.MAX_ALERTS_PER_OWNER - 1; i++) useCase.create(comando("demo"));

        assertThatCode(() -> useCase.create(comando("demo"))).doesNotThrowAnyException();
        assertThat(repo.countByOwner("demo")).isEqualTo(CreateAlertUseCase.MAX_ALERTS_PER_OWNER);
    }

    @Test
    void conElMaximoAlcanzadoLaSiguienteLanzaConflictoYNoGuardaNada() {
        var repo = new StubRepository();
        var useCase = new CreateAlertUseCase(repo);
        for (int i = 0; i < CreateAlertUseCase.MAX_ALERTS_PER_OWNER; i++) useCase.create(comando("demo"));

        assertThatThrownBy(() -> useCase.create(comando("demo")))
                .isInstanceOf(TooManyAlertsException.class)
                .isInstanceOf(ConflictException.class) // el handler global lo devuelve como 409
                .hasMessageContaining("máximo de 50 alertas");
        assertThat(repo.countByOwner("demo")).isEqualTo(50);
    }

    @Test
    void elTopeEsPorUsuarioYNoAfectaALosDemas() {
        var repo = new StubRepository();
        var useCase = new CreateAlertUseCase(repo);
        for (int i = 0; i < CreateAlertUseCase.MAX_ALERTS_PER_OWNER; i++) useCase.create(comando("demo"));

        assertThatCode(() -> useCase.create(comando("otro"))).doesNotThrowAnyException();
    }

    @Test
    void alBorrarUnaAlertaSePuedeCrearOtra() {
        var repo = new StubRepository();
        var useCase = new CreateAlertUseCase(repo);
        PriceAlert primera = null;
        for (int i = 0; i < CreateAlertUseCase.MAX_ALERTS_PER_OWNER; i++) {
            var creada = useCase.create(comando("demo"));
            if (primera == null) primera = creada;
        }
        repo.deleteById(primera.id());

        assertThatCode(() -> useCase.create(comando("demo"))).doesNotThrowAnyException();
    }

    @Test
    void conAltasSimultaneasElTopeSigueSiendoExacto() throws Exception {
        var repo = new StubRepository();
        var useCase = new CreateAlertUseCase(repo);
        var pool = Executors.newFixedThreadPool(16);
        try {
            var salida = new CountDownLatch(1);
            var tareas = new ArrayList<Future<?>>();
            for (int i = 0; i < 200; i++) {
                tareas.add(pool.submit(() -> {
                    salida.await();
                    try {
                        useCase.create(comando("demo"));
                    } catch (TooManyAlertsException esperado) {
                        // las que sobran
                    }
                    return null;
                }));
            }
            salida.countDown();
            for (var t : tareas) t.get();
        } finally {
            pool.shutdownNow();
        }

        assertThat(repo.countByOwner("demo")).isEqualTo(CreateAlertUseCase.MAX_ALERTS_PER_OWNER);
    }

    /** Repositorio en memoria; el guardado cuesta un instante para que sin sincronizar las altas se pisen. */
    static class StubRepository implements AlertRepository {
        final List<PriceAlert> alerts = Collections.synchronizedList(new ArrayList<>());

        @Override
        public PriceAlert save(PriceAlert alert) {
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            alerts.add(alert);
            return alert;
        }

        @Override public Optional<PriceAlert> findById(UUID id) { return Optional.empty(); }
        @Override public PageResult<PriceAlert> findByOwner(String owner, PageQuery q) {
            return new PageResult<>(List.of(), 0, 20, 0, 0);
        }
        @Override public long countByOwner(String owner) {
            synchronized (alerts) {
                return alerts.stream().filter(a -> a.owner().equals(owner)).count();
            }
        }
        @Override public void deleteById(UUID id) { alerts.removeIf(a -> a.id().equals(id)); }
        @Override public List<PriceAlert> findAllActive() { return List.of(); }
    }
}
