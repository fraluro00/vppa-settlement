package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.AlertNotification;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import org.springframework.stereotype.Component;

@Component
public class ListAlertNotificationsUseCase {

    private final AlertNotificationRepository repository;

    public ListAlertNotificationsUseCase(AlertNotificationRepository repository) {
        this.repository = repository;
    }

    public PageResult<AlertNotification> list(String owner, PageQuery query) {
        return repository.findByOwner(owner, query);
    }
}
