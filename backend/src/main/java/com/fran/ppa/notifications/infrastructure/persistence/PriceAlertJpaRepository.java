package com.fran.ppa.notifications.infrastructure.persistence;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface PriceAlertJpaRepository extends JpaRepository<PriceAlertEntity, UUID> {

    Page<PriceAlertEntity> findByOwner(String owner, Pageable pageable);

    long countByOwner(String owner);

    java.util.List<PriceAlertEntity> findByActiveTrue();
}
