package com.fran.ppa.notifications.infrastructure.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PriceAlertJpaRepository extends JpaRepository<PriceAlertEntity, UUID> {}
