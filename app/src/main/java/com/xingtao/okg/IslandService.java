package com.xingtao.okg;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public class IslandService extends Service {
    public static final String ACTION_RESIZE = "com.xingtao.okg.RESIZE";
    public static final String EXTRA_SIZE = "island_size";
    public static final String EXTRA_LENGTH = "island_length";
    private WindowManager wm;
    private View island;
    private TextView label;
    private boolean expanded = false;
    private int islandSize = 100;
    private int islandLength = 190;
    private WindowManager.LayoutParams params;

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            if (label != null && level >= 0 && !expanded) {
                label.setText(status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL ? "⚡ 正在充电 · " + level + "%" : "电量 " + level + "%");
            }
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        createForegroundNotification();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        islandSize = getSharedPreferences("okg", MODE_PRIVATE).getInt("island_size", 100);
        islandLength = getSharedPreferences("okg", MODE_PRIVATE).getInt("island_length", 190);
        showIsland();
        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            boolean changed = false;
            if (intent.hasExtra(EXTRA_SIZE)) {
                islandSize = clamp(intent.getIntExtra(EXTRA_SIZE, 100), 70, 150);
                changed = true;
            }
            if (intent.hasExtra(EXTRA_LENGTH)) {
                islandLength = clamp(intent.getIntExtra(EXTRA_LENGTH, 190), 120, 320);
                changed = true;
            }
            if (changed) {
                getSharedPreferences("okg", MODE_PRIVATE).edit()
                    .putInt("island_size", islandSize).putInt("island_length", islandLength).apply();
                applyDimensions();
            }
        }
        return START_STICKY;
    }

    private int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }

    private void createForegroundNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            android.app.NotificationChannel channel = new android.app.NotificationChannel(
                "okg_island", "OKg 灵动岛服务", android.app.NotificationManager.IMPORTANCE_MIN);
            android.app.NotificationManager manager =
                (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            manager.createNotificationChannel(channel);
        }
        android.app.Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new android.app.Notification.Builder(this, "okg_island")
            : new android.app.Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("OKg 灵动岛正在运行")
            .setContentText("灵动岛正在运行")
            .setOngoing(true);
        startForeground(1001, builder.build());
    }

    private void showIsland() {
        if (island != null) return;
        LinearLayout capsule = new LinearLayout(this);
        capsule.setGravity(Gravity.CENTER);
        capsule.setOrientation(LinearLayout.HORIZONTAL);
        capsule.setPadding(dp(18), dp(9), dp(18), dp(9));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.BLACK);
        bg.setCornerRadius(dp(40));
        bg.setStroke(dp(1), 0xFF292929);
        capsule.setBackground(bg);

        label = new TextView(this);
        label.setText("OKg · 灵动岛");
        label.setTextColor(Color.WHITE);
        label.setTextSize(12);
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        capsule.addView(label);
        capsule.setOnClickListener(v -> toggle());

        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
        params = new WindowManager.LayoutParams(
            dp(islandLength), WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.y = dp(8);
        island = capsule;
        applyDimensions();
        wm.addView(island, params);
    }

    private void applyDimensions() {
        if (island == null || params == null) return;
        params.width = dp(islandLength);
        wm.updateViewLayout(island, params);
        island.setScaleX(islandSize / 100f);
        island.setScaleY(islandSize / 100f);
    }

    private void toggle() {
        expanded = !expanded;
        label.setText(expanded ? "OKg 灵动岛  •  点击收起" : "OKg · 灵动岛");
        island.animate().scaleX((expanded ? 1.12f : 1f) * islandSize / 100f)
            .scaleY((expanded ? 1.12f : 1f) * islandSize / 100f).setDuration(180).start();
    }

    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override public void onDestroy() {
        try { unregisterReceiver(battery); } catch (Exception ignored) {}
        if (wm != null && island != null) wm.removeView(island);
        island = null;
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
