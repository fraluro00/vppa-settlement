package com.fran.ppa.notifications.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "price_alert")
class PriceAlertEntity {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "owner", nullable = false)
    private String owner;

    @Column(name = "threshold_eur_mwh", nullable = false)
    private BigDecimal thresholdEurMwh;

    @Column(name = "direction", nullable = false)
    private String direction;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected PriceAlertEntity() {}

    PriceAlertEntity(UUID id, String owner, BigDecimal thresholdEurMwh,
                     String direction, boolean active) {
        this.id = id;
        this.owner = owner;
        this.thresholdEurMwh = thresholdEurMwh;
        this.direction = direction;
        this.active = active;
    }

    UUID getId() { return id; }
    String getOwner() { return owner; }
    BigDecimal getThresholdEurMwh() { return thresholdEurMwh; }
    String getDirection() { return direction; }
    boolean isActive() { return active; }
    OffsetDateTime getCreatedAt() { return createdAt; }
}
