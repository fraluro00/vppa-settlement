package com.fran.ppa.contracts.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "ppa_contract")
class PpaContractEntity {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "counterparty", nullable = false)
    private String counterparty;

    @Column(name = "type", nullable = false)
    private String type;

    @Column(name = "technology", nullable = false)
    private String technology;

    @Column(name = "fixed_price_eur_mwh", nullable = false)
    private BigDecimal fixedPriceEurMwh;

    @Column(name = "capacity_mw", nullable = false)
    private BigDecimal capacityMw;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "created_at", insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected PpaContractEntity() {}

    PpaContractEntity(UUID id, String counterparty, String type, String technology,
                      BigDecimal fixedPriceEurMwh, BigDecimal capacityMw,
                      LocalDate startDate, LocalDate endDate) {
        this.id = id;
        this.counterparty = counterparty;
        this.type = type;
        this.technology = technology;
        this.fixedPriceEurMwh = fixedPriceEurMwh;
        this.capacityMw = capacityMw;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    UUID getId() { return id; }
    String getCounterparty() { return counterparty; }
    String getType() { return type; }
    String getTechnology() { return technology; }
    BigDecimal getFixedPriceEurMwh() { return fixedPriceEurMwh; }
    BigDecimal getCapacityMw() { return capacityMw; }
    LocalDate getStartDate() { return startDate; }
    LocalDate getEndDate() { return endDate; }
    OffsetDateTime getCreatedAt() { return createdAt; }
}
