package com.fran.ppa.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.AlertEvaluator;
import com.fran.ppa.notifications.domain.AlertNotification;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.events.PriceIngested;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EvaluateAlertsUseCaseTest {

    private static final OffsetDateTime HOUR = OffsetDateTime.parse("2026-11-15T10:00:00+01:00");
    private static final UUID ALERT_ID = UUID.randomUUID();

    private static PriceIngested evento(BigDecimal price) {
        return new PriceIngested(UUID.randomUUID(), "PriceIngested", 1, OffsetDateTime.now(),
                LocalDate.of(2026, 11, 15),
                List.of(new PriceIngested.HourPrice(HOUR, price)));
    }

    @Test
    void precioPorEncimaDisparaYPublicaSSE() {
        var alert = new PriceAlert(ALERT_ID, "viewer", new BigDecimal("50.00"), AlertDirection.ABOVE, true);
        var alertRepo = new InMemoryAlertRepo(List.of(alert));
        var notifRepo = new CapturingNotificationRepo();
        var publisher = new CapturingNotificationPublisher();
        var useCase = new EvaluateAlertsUseCase(alertRepo, notifRepo, publisher, new AlertEvaluator());

        useCase.evaluate(evento(new BigDecimal("60.00")));

        assertThat(notifRepo.inserted).hasSize(1);
        assertThat(publisher.calls).hasSize(1);
        assertThat(publisher.calls.get(0).peakPrice()).isEqualByComparingTo("60.00");
    }

    @Test
    void mismoEventoDosVecesPublicaSSESoloLaPrimeraVez() {
        var alert = new PriceAlert(ALERT_ID, "viewer", new BigDecimal("50.00"), AlertDirection.ABOVE, true);
        var alertRepo = new InMemoryAlertRepo(List.of(alert));
        var notifRepo = new CapturingNotificationRepo();
        var publisher = new CapturingNotificationPublisher();
        var useCase = new EvaluateAlertsUseCase(alertRepo, notifRepo, publisher, new AlertEvaluator());

        useCase.evaluate(evento(new BigDecimal("60.00")));
        notifRepo.returnEmpty = true;
        useCase.evaluate(evento(new BigDecimal("60.00")));

        assertThat(publisher.calls).hasSize(1);
    }

    @Test
    void precioNoCruzaUmbralNoPublicaNada() {
        var alert = new PriceAlert(ALERT_ID, "viewer", new BigDecimal("100.00"), AlertDirection.ABOVE, true);
        var alertRepo = new InMemoryAlertRepo(List.of(alert));
        var notifRepo = new CapturingNotificationRepo();
        var publisher = new CapturingNotificationPublisher();
        var useCase = new EvaluateAlertsUseCase(alertRepo, notifRepo, publisher, new AlertEvaluator());

        useCase.evaluate(evento(new BigDecimal("60.00")));

        assertThat(notifRepo.inserted).isEmpty();
        assertThat(publisher.calls).isEmpty();
    }

    // ── Dobles ───────────────────────────────────────────────────────────────

    static class InMemoryAlertRepo implements AlertRepository {
        private final List<PriceAlert> alerts;

        InMemoryAlertRepo(List<PriceAlert> alerts) { this.alerts = alerts; }

        @Override public List<PriceAlert> findAllActive() { return alerts; }
        @Override public long countByOwner(String owner) { return 0; }
        @Override public PriceAlert save(PriceAlert a) { return a; }
        @Override public Optional<PriceAlert> findById(UUID id) { return Optional.empty(); }
        @Override public PageResult<PriceAlert> findByOwner(String o, PageQuery q) {
            return new PageResult<>(List.of(), 0, 20, 0, 0);
        }
        @Override public void deleteById(UUID id) {}
    }

    static class CapturingNotificationRepo implements AlertNotificationRepository {
        final List<AlertNotification> inserted = new ArrayList<>();
        boolean returnEmpty = false;

        @Override
        public List<AlertNotification> insertIgnoring(List<AlertNotification> notifications) {
            if (returnEmpty) return List.of();
            inserted.addAll(notifications);
            return new ArrayList<>(notifications);
        }

        @Override
        public PageResult<AlertNotification> findByOwner(String owner, PageQuery query) {
            return new PageResult<>(List.of(), 0, 20, 0, 0);
        }
    }

    static class CapturingNotificationPublisher implements NotificationPublisher {
        final List<AlertTriggeredPayload> calls = new ArrayList<>();

        @Override
        public void notify(String owner, AlertTriggeredPayload payload) {
            calls.add(payload);
        }
    }
}
