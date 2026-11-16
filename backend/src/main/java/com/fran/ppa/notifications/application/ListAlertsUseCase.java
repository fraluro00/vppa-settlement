package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import org.springframework.stereotype.Component;

@Component
public class ListAlertsUseCase {

    private final AlertRepository repository;

    public ListAlertsUseCase(AlertRepository repository) {
        this.repository = repository;
    }

    public PageResult<PriceAlert> list(String owner, PageQuery query) {
        return repository.findByOwner(owner, query);
    }
}
