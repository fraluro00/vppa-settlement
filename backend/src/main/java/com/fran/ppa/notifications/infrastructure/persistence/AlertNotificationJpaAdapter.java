package com.fran.ppa.notifications.infrastructure.persistence;

import com.fran.ppa.notifications.application.AlertNotificationRepository;
import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.AlertNotification;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AlertNotificationJpaAdapter implements AlertNotificationRepository {

    private final AlertNotificationJpaRepository jpa;
    private final JdbcTemplate jdbc;

    public AlertNotificationJpaAdapter(AlertNotificationJpaRepository jpa, JdbcTemplate jdbc) {
        this.jpa = jpa;
        this.jdbc = jdbc;
    }

    @Override
    public List<AlertNotification> insertIgnoring(List<AlertNotification> notifications) {
        var inserted = new ArrayList<AlertNotification>();
        for (var n : notifications) {
            int rows = jdbc.update("""
                    INSERT INTO alert_notification (id, alert_id, owner, hour, price_eur_mwh, direction)
                    VALUES (?, ?, ?, ?, ?, ?)
                    ON CONFLICT (alert_id, hour) DO NOTHING
                    """,
                    n.id(), n.alertId(), n.owner(),
                    n.hour(), n.priceEurMwh(), n.direction().name());
            if (rows == 1) {
                inserted.add(n);
            }
        }
        return inserted;
    }

    @Override
    public PageResult<AlertNotification> findByOwner(String owner, PageQuery query) {
        var pageable = PageRequest.of(query.page(), query.size());
        var page = jpa.findByOwnerOrderByHourDesc(owner, pageable);
        var content = page.getContent().stream().map(AlertNotificationJpaAdapter::toDomain).toList();
        return new PageResult<>(content, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    private static AlertNotification toDomain(AlertNotificationEntity e) {
        return new AlertNotification(
                e.getId(), e.getAlertId(), e.getOwner(),
                e.getHour(), e.getPriceEurMwh(),
                AlertDirection.valueOf(e.getDirection()));
    }
}
