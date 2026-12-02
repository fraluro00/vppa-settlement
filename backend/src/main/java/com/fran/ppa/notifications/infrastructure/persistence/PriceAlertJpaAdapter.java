package com.fran.ppa.notifications.infrastructure.persistence;

import com.fran.ppa.notifications.application.AlertRepository;
import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
public class PriceAlertJpaAdapter implements AlertRepository {

    private final PriceAlertJpaRepository jpa;

    public PriceAlertJpaAdapter(PriceAlertJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public PriceAlert save(PriceAlert alert) {
        return toDomain(jpa.save(toEntity(alert)));
    }

    @Override
    public Optional<PriceAlert> findById(UUID id) {
        return jpa.findById(id).map(PriceAlertJpaAdapter::toDomain);
    }

    @Override
    public PageResult<PriceAlert> findByOwner(String owner, PageQuery query) {
        var sort = Sort.by("createdAt").descending().and(Sort.by("id"));
        var pageable = PageRequest.of(query.page(), query.size(), sort);
        var page = jpa.findByOwner(owner, pageable);
        var content = page.getContent().stream().map(PriceAlertJpaAdapter::toDomain).toList();
        return new PageResult<>(content, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    @Override
    public long countByOwner(String owner) {
        return jpa.countByOwner(owner);
    }

    @Override
    public void deleteById(UUID id) {
        jpa.deleteById(id);
    }

    @Override
    public List<PriceAlert> findAllActive() {
        return jpa.findByActiveTrue().stream()
                .map(PriceAlertJpaAdapter::toDomain)
                .toList();
    }

    private static PriceAlertEntity toEntity(PriceAlert a) {
        return new PriceAlertEntity(
                a.id(), a.owner(), a.thresholdEurMwh(), a.direction().name(), a.active());
    }

    private static PriceAlert toDomain(PriceAlertEntity e) {
        return new PriceAlert(
                e.getId(), e.getOwner(), e.getThresholdEurMwh(),
                AlertDirection.valueOf(e.getDirection()), e.isActive());
    }
}
