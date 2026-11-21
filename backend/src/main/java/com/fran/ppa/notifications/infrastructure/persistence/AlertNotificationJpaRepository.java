package com.fran.ppa.notifications.infrastructure.persistence;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface AlertNotificationJpaRepository extends JpaRepository<AlertNotificationEntity, UUID> {

    Page<AlertNotificationEntity> findByOwnerOrderByHourDesc(String owner, Pageable pageable);
}
