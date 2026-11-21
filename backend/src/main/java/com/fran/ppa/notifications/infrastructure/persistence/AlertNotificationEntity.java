package com.fran.ppa.notifications.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "alert_notification")
class AlertNotificationEntity {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "alert_id", nullable = false)
    private UUID alertId;

    @Column(name = "owner", nullable = false)
    private String owner;

    @Column(name = "hour", nullable = false)
    private OffsetDateTime hour;

    @Column(name = "price_eur_mwh", nullable = false)
    private BigDecimal priceEurMwh;

    @Column(name = "direction", nullable = false)
    private String direction;

    @Column(name = "notified_at", insertable = false, updatable = false)
    private OffsetDateTime notifiedAt;

    protected AlertNotificationEntity() {}

    AlertNotificationEntity(UUID id, UUID alertId, String owner,
                             OffsetDateTime hour, BigDecimal priceEurMwh, String direction) {
        this.id = id;
        this.alertId = alertId;
        this.owner = owner;
        this.hour = hour;
        this.priceEurMwh = priceEurMwh;
        this.direction = direction;
    }

    UUID getId() { return id; }
    UUID getAlertId() { return alertId; }
    String getOwner() { return owner; }
    OffsetDateTime getHour() { return hour; }
    BigDecimal getPriceEurMwh() { return priceEurMwh; }
    String getDirection() { return direction; }
    OffsetDateTime getNotifiedAt() { return notifiedAt; }
}
