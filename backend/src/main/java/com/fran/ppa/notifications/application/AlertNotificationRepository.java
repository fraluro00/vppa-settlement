package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.AlertNotification;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.util.List;

public interface AlertNotificationRepository {

    List<AlertNotification> insertIgnoring(List<AlertNotification> notifications);

    PageResult<AlertNotification> findByOwner(String owner, PageQuery query);
}
