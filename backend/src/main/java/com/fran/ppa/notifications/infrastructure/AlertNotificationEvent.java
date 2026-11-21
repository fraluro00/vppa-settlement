package com.fran.ppa.notifications.infrastructure;

import com.fran.ppa.notifications.application.AlertTriggeredPayload;

record AlertNotificationEvent(String owner, AlertTriggeredPayload payload) {}
