package com.xingtao.okg;

import android.content.Intent;
import android.content.SharedPreferences;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.app.Notification;
import android.os.Bundle;
import android.media.session.MediaSession;
import android.os.Parcelable;
import android.app.PendingIntent;
import java.util.Locale;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashSet;
import java.util.Set;

public class NotificationRelayService extends NotificationListenerService {
    private static final String PREFS = "okg_notification_dedupe";
    private static final String SEEN_KEYS = "seen_notification_keys";
    private static final int MAX_SEEN = 300;

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;

        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;

        Bundle extras = n.extras;
        CharSequence titleValue = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textValue = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (textValue == null) textValue = extras.getCharSequence(Notification.EXTRA_TEXT);

        String title = titleValue == null ? "" : titleValue.toString().trim();
        String text = textValue == null ? "" : textValue.toString().trim();
        if (title.isEmpty() && text.isEmpty()) return;

        // Persistent/ongoing notifications (for example VPN connection status)
        // often update their text, traffic counters or connection duration.
        // Deduplicate these by notification identity, not by changing content.
        // Ordinary notifications keep content-based deduplication.
        String fingerprint;
        boolean ongoing = (n.flags & Notification.FLAG_ONGOING_EVENT) != 0
                || (n.flags & Notification.FLAG_NO_CLEAR) != 0
                || Notification.CATEGORY_SERVICE.equals(n.category)
                || Notification.CATEGORY_PROGRESS.equals(n.category);
        if (ongoing) {
            fingerprint = "ongoing:" + sbn.getKey();
        } else {
            fingerprint = "content:" + fingerprint(sbn, title, text);
        }
        if (wasAlreadyShown(fingerprint)) return;

        String eventType = "notification";
        if (Notification.CATEGORY_CALL.equals(n.category)) {
            eventType = "call";
        } else if (Notification.CATEGORY_TRANSPORT.equals(n.category)
                || extras.containsKey("android.mediaSession")) {
            eventType = "music";
        }

        Intent event = new Intent(this, IslandService.class);
        event.setAction(IslandService.ACTION_SHOW);
        event.putExtra(IslandService.EXTRA_TITLE, title.isEmpty()
                ? ("call".equals(eventType) ? "来电" : "新通知") : title);
        event.putExtra(IslandService.EXTRA_TEXT, text);
        event.putExtra(IslandService.EXTRA_TYPE, eventType);
        if ("call".equals(eventType) && n.actions != null) {
            for (Notification.Action action : n.actions) {
                if (action == null || action.actionIntent == null || action.title == null) continue;
                String label = action.title.toString().toLowerCase(Locale.ROOT);
                if (label.contains("接听") || label.contains("answer") || label.contains("accept")) {
                    event.putExtra(IslandService.EXTRA_CALL_ANSWER, action.actionIntent);
                } else if (label.contains("拒绝") || label.contains("挂断") ||
                        label.contains("decline") || label.contains("reject") || label.contains("hang up")) {
                    event.putExtra(IslandService.EXTRA_CALL_DECLINE, action.actionIntent);
                }
            }
        }
        if ("music".equals(eventType) && android.os.Build.VERSION.SDK_INT >= 21) {
            Parcelable token = extras.getParcelable(Notification.EXTRA_MEDIA_SESSION);
            if (token instanceof MediaSession.Token) {
                event.putExtra(IslandService.EXTRA_MEDIA_TOKEN, token);
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(event);
        else startService(event);
    }

    private String fingerprint(StatusBarNotification sbn, String title, String text) {
        String raw = sbn.getPackageName() + "|" + sbn.getId() + "|" +
                String.valueOf(sbn.getTag()) + "|" + title + "|" + text;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : digest) result.append(String.format(java.util.Locale.ROOT, "%02x", b));
            return result.toString();
        } catch (Exception ignored) {
            return Integer.toHexString(raw.hashCode());
        }
    }

    private boolean wasAlreadyShown(String fingerprint) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        Set<String> saved = prefs.getStringSet(SEEN_KEYS, null);
        LinkedHashSet<String> seen = saved == null
                ? new LinkedHashSet<>() : new LinkedHashSet<>(saved);
        if (seen.contains(fingerprint)) return true;

        seen.add(fingerprint);
        while (seen.size() > MAX_SEEN) {
            String oldest = seen.iterator().next();
            seen.remove(oldest);
        }
        prefs.edit().putStringSet(SEEN_KEYS, seen).apply();
        return false;
    }
}
