package com.fran.ppa.contracts.infrastructure.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PpaContractJpaRepository extends JpaRepository<PpaContractEntity, UUID> {}
