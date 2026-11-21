package com.fran.ppa.notifications.application;

public interface NotificationPublisher {

    void notify(String owner, AlertTriggeredPayload payload);
}
