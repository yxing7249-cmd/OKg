package com.xingtao.okg;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class NotificationRelayService extends NotificationListenerService {
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        // Notification access is declared for the next iteration's preview integration.
        // Do not expose notification contents outside the device.
    }
}
