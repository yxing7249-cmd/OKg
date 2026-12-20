package com.xingtao.okg;

import android.content.Intent;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.app.Notification;
import android.os.Bundle;

public class NotificationRelayService extends NotificationListenerService {
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        Bundle extras = n.extras;
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (text == null) text = extras.getCharSequence(Notification.EXTRA_TEXT);
        if ((title == null || title.length() == 0) && (text == null || text.length() == 0)) return;

        Intent event = new Intent(this, IslandService.class);
        event.setAction(IslandService.ACTION_SHOW);
        event.putExtra(IslandService.EXTRA_TITLE, title == null ? "新通知" : title.toString());
        event.putExtra(IslandService.EXTRA_TEXT, text == null ? "" : text.toString());
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(event);
        else startService(event);
    }
}
