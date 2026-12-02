package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AlertRepository {

    PriceAlert save(PriceAlert alert);

    Optional<PriceAlert> findById(UUID id);

    PageResult<PriceAlert> findByOwner(String owner, PageQuery query);

    long countByOwner(String owner);

    void deleteById(UUID id);

    List<PriceAlert> findAllActive();
}
