package com.xingtao.okg;

import android.content.Intent;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.app.Notification;
import android.os.Bundle;

import java.util.Locale;

public class NotificationRelayService extends NotificationListenerService {
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;

        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;

        Bundle extras = n.extras;
        CharSequence titleValue = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textValue = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (textValue == null) textValue = extras.getCharSequence(Notification.EXTRA_TEXT);

        String title = titleValue == null ? "" : titleValue.toString();
        String text = textValue == null ? "" : textValue.toString();

        // Ignore persistent proxy/VPN status notifications (traffic counters,
        // connection state and speed updates). These are refreshed constantly
        // by proxy apps and should not repeatedly open the dynamic island.
        if (isProxyStatusNotification(sbn, n, title, text)) return;

        if (title.trim().isEmpty() && text.trim().isEmpty()) return;

        Intent event = new Intent(this, IslandService.class);
        event.setAction(IslandService.ACTION_SHOW);
        event.putExtra(IslandService.EXTRA_TITLE, title.isEmpty() ? "新通知" : title);
        event.putExtra(IslandService.EXTRA_TEXT, text);
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(event);
        else startService(event);
    }

    private boolean isProxyStatusNotification(StatusBarNotification sbn,
                                               Notification notification,
                                               String title, String text) {
        String content = (title + " " + text + " " + sbn.getPackageName())
                .toLowerCase(Locale.ROOT);

        String[] proxyKeywords = {
                "edgetunnel", "edge tunnel", "proxy", "vpn", "tunnel",
                "代理", "代理服务", "代理连接", "流量统计", "上传速度", "下载速度"
        };
        for (String keyword : proxyKeywords) {
            if (content.contains(keyword)) return true;
        }

        // Also suppress ongoing service notifications that continuously report
        // network throughput, even when the app uses a different display name.
        boolean ongoing = (notification.flags & Notification.FLAG_ONGOING_EVENT) != 0;
        boolean service = Notification.CATEGORY_SERVICE.equals(notification.category);
        boolean hasTrafficRate = content.matches("(?s).*\\b[0-9]+(?:\\.[0-9]+)?\\s*(?:b/s|kb/s|mb/s|gb/s)\\b.*")
                || content.contains("↑") || content.contains("↓");
        return (ongoing || service) && hasTrafficRate;
    }
}
