package com.xingtao.okg;

import android.app.Service;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public class IslandService extends Service {
    public static final String ACTION_RESIZE = "com.xingtao.okg.RESIZE";
    public static final String ACTION_SHOW = "com.xingtao.okg.SHOW";
    public static final String EXTRA_SIZE = "island_size";
    public static final String EXTRA_LENGTH = "island_length";
    public static final String EXTRA_TITLE = "event_title";
    public static final String EXTRA_TEXT = "event_text";
    public static final String EXTRA_TYPE = "event_type";
    public static final String EXTRA_MEDIA_TOKEN = "media_token";
    public static final String EXTRA_CALL_ANSWER = "call_answer";
    public static final String EXTRA_CALL_DECLINE = "call_decline";

    private WindowManager wm;
    private LinearLayout island;
    private TextView titleView, detailView, iconView;
    private LinearLayout contentLayout;
    private TextView mediaControl;
    private MediaController mediaController;
    private TextView answerControl, declineControl;
    private PendingIntent answerAction, declineAction;
    private ValueAnimator widthAnimator;
    private WindowManager.LayoutParams params;
    private GradientDrawable islandBackground;
    private int islandSize = 100, islandLength = 190;
    private boolean expanded = false;
    private String currentType = "notification";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable dismiss = () -> hideIsland();

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_POWER_CONNECTED.equals(i.getAction())) {
                int level = getBatteryLevel();
                showEvent("正在充电", level >= 0 ? "电量 " + level + "%" : "已连接电源", 4500, "battery");
            } else if (Intent.ACTION_POWER_DISCONNECTED.equals(i.getAction())) {
                if (island != null && titleView != null
                        && "正在充电".contentEquals(titleView.getText())) {
                    hideIsland();
                }
            }
        }
    };

    private int getBatteryLevel() {
        Intent status = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return status == null ? -1 : status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
    }

    @Override public void onCreate() {
        super.onCreate();
        createForegroundNotification();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        islandSize = getSharedPreferences("okg", MODE_PRIVATE).getInt("island_size", 100);
        islandLength = getSharedPreferences("okg", MODE_PRIVATE).getInt("island_length", 190);
        IntentFilter powerFilter = new IntentFilter();
        powerFilter.addAction(Intent.ACTION_POWER_CONNECTED);
        powerFilter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(battery, powerFilter);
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
            if (ACTION_SHOW.equals(intent.getAction())) {
                String title = intent.getStringExtra(EXTRA_TITLE);
                String body = intent.getStringExtra(EXTRA_TEXT);
                String type = intent.getStringExtra(EXTRA_TYPE);
                if (Build.VERSION.SDK_INT >= 21) {
                    MediaSession.Token token = intent.getParcelableExtra(EXTRA_MEDIA_TOKEN);
                    mediaController = token == null ? null : new MediaController(this, token);
                }
                answerAction = intent.getParcelableExtra(EXTRA_CALL_ANSWER);
                declineAction = intent.getParcelableExtra(EXTRA_CALL_DECLINE);
                showEvent(title == null || title.trim().isEmpty() ? "新通知" : title,
                    body == null ? "" : body, 5000,
                    type == null ? "notification" : type);
            }
        }
        return START_STICKY;
    }

    private int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }

    private void createForegroundNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            android.app.NotificationChannel channel = new android.app.NotificationChannel(
                "okg_island", "OKg 后台事件监听", android.app.NotificationManager.IMPORTANCE_MIN);
            android.app.NotificationManager manager =
                (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            manager.createNotificationChannel(channel);
        }
        android.app.Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new android.app.Notification.Builder(this, "okg_island")
            : new android.app.Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("OKg 动态灵动岛已启用")
            .setContentText("仅在通知或充电等事件发生时显示胶囊")
            .setOngoing(true);
        startForeground(1001, builder.build());
    }

    private void showEvent(String title, String detail, long duration) {
        showEvent(title, detail, duration, "notification");
    }

    private void showEvent(String title, String detail, long duration, String type) {
        currentType = type == null ? "notification" : type;
        handler.removeCallbacks(dismiss);
        if (island == null) createIsland();
        if (widthAnimator != null) widthAnimator.cancel();
        titleView.setText(title);
        detailView.setText(detail);
        if ("music".equals(currentType)) {
            iconView.setText("♫");
            iconView.setTextColor(0xFFFFFFFF);
        } else if ("call".equals(currentType)) {
            iconView.setText("☎");
            iconView.setTextColor(0xFF35D66F);
        } else if ("battery".equals(currentType)) {
            iconView.setText("⚡");
            iconView.setTextColor(0xFF35D66F);
        } else {
            iconView.setText("●");
            iconView.setTextColor(0xFFFFFFFF);
        }
        detailView.setVisibility(detail == null || detail.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        updateMediaControl();
        updateCallControls();
        expanded = false;
        island.setVisibility(android.view.View.VISIBLE);
        island.setAlpha(1f);
        island.setScaleX(islandSize / 100f);
        island.setScaleY(islandSize / 100f);
        contentLayout.setVisibility(android.view.View.VISIBLE);
        contentLayout.setAlpha(0f);
        params.width = dp(48);
        wm.updateViewLayout(island, params);
        island.setScaleX(islandSize / 100f * 0.94f);
        island.setScaleY(islandSize / 100f * 0.94f);
        animateWidth(dp(48), dp(islandLength), 420, () -> {
            island.animate().scaleX(islandSize / 100f).scaleY(islandSize / 100f)
                .setDuration(150).start();
            contentLayout.animate().alpha(1f).setDuration(220).start();
        });
        handler.postDelayed(dismiss, duration);
    }

    private void createIsland() {
        island = new LinearLayout(this);
        island.setOrientation(LinearLayout.HORIZONTAL);
        island.setGravity(Gravity.CENTER_VERTICAL);
        island.setPadding(dp(7), dp(7), dp(7), dp(7));
        // iPhone-style Dynamic Island: clean, solid black capsule.
        islandBackground = new GradientDrawable();
        islandBackground.setColor(Color.BLACK);
        islandBackground.setCornerRadius(dp(40));
        island.setBackground(islandBackground);
        island.setElevation(dp(14));
        island.addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateCornerRadius());

        iconView = new TextView(this);
        iconView.setText("●");
        iconView.setTextColor(Color.WHITE);
        iconView.setTextSize(19);
        iconView.setGravity(Gravity.CENTER);
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setShape(GradientDrawable.OVAL);
        iconBg.setColor(Color.BLACK);
        iconBg.setStroke(0, Color.TRANSPARENT);
        iconView.setBackground(iconBg);
        island.addView(iconView, new LinearLayout.LayoutParams(dp(34), dp(34)));

        contentLayout = new LinearLayout(this);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams contentParams =
            new LinearLayout.LayoutParams(0, WindowManager.LayoutParams.WRAP_CONTENT, 1f);
        contentParams.leftMargin = dp(9);
        island.addView(contentLayout, contentParams);

        mediaControl = new TextView(this);
        mediaControl.setTextColor(Color.WHITE);
        mediaControl.setTextSize(17);
        mediaControl.setGravity(Gravity.CENTER);
        mediaControl.setPadding(dp(7), 0, dp(5), 0);
        mediaControl.setVisibility(android.view.View.GONE);
        mediaControl.setOnClickListener(v -> toggleMediaPlayback());
        island.addView(mediaControl, new LinearLayout.LayoutParams(dp(34), dp(34)));

        answerControl = new TextView(this);
        answerControl.setText("接听");
        answerControl.setTextColor(0xFF35D66F);
        answerControl.setTextSize(11);
        answerControl.setGravity(Gravity.CENTER);
        answerControl.setVisibility(android.view.View.GONE);
        answerControl.setOnClickListener(v -> sendCallAction(answerAction));
        island.addView(answerControl, new LinearLayout.LayoutParams(dp(40), dp(34)));

        declineControl = new TextView(this);
        declineControl.setText("拒绝");
        declineControl.setTextColor(0xFFFF6666);
        declineControl.setTextSize(11);
        declineControl.setGravity(Gravity.CENTER);
        declineControl.setVisibility(android.view.View.GONE);
        declineControl.setOnClickListener(v -> sendCallAction(declineAction));
        island.addView(declineControl, new LinearLayout.LayoutParams(dp(40), dp(34)));

        titleView = new TextView(this);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(13);
        titleView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        titleView.setSingleLine(true);
        contentLayout.addView(titleView);

        detailView = new TextView(this);
        detailView.setTextColor(0xFFCCCCCC);
        detailView.setTextSize(11);
        detailView.setSingleLine(true);
        contentLayout.addView(detailView);
        contentLayout.setVisibility(android.view.View.INVISIBLE);

        island.setOnClickListener(v -> {
            expanded = !expanded;
            detailView.setVisibility(expanded ? android.view.View.VISIBLE : android.view.View.GONE);
            island.animate().scaleY((expanded ? 1.08f : 1f) * islandSize / 100f)
                .setDuration(180).start();
            handler.removeCallbacks(dismiss);
            handler.postDelayed(dismiss, expanded ? 8000 : 4000);
        });

        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
        int windowFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        params = new WindowManager.LayoutParams(dp(48), WindowManager.LayoutParams.WRAP_CONTENT,
            type, windowFlags, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.y = dp(8);
        island.setVisibility(android.view.View.GONE);
        wm.addView(island, params);
        applyDimensions();
    }

    private void updateMediaControl() {
        if (mediaControl == null) return;
        boolean show = "music".equals(currentType) && mediaController != null;
        mediaControl.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE);
        if (show) refreshMediaIcon();
    }

    private void refreshMediaIcon() {
        if (mediaControl == null || mediaController == null) return;
        PlaybackState state = mediaController.getPlaybackState();
        boolean playing = state != null && state.getState() == PlaybackState.STATE_PLAYING;
        mediaControl.setText(playing ? "Ⅱ" : "▶");
        mediaControl.setContentDescription(playing ? "暂停播放" : "继续播放");
    }

    private void toggleMediaPlayback() {
        if (mediaController == null) return;
        PlaybackState state = mediaController.getPlaybackState();
        boolean playing = state != null && state.getState() == PlaybackState.STATE_PLAYING;
        try {
            if (playing) mediaController.getTransportControls().pause();
            else mediaController.getTransportControls().play();
        } catch (Exception ignored) {}
        mediaControl.postDelayed(this::refreshMediaIcon, 300);
    }

    private void updateCallControls() {
        if (answerControl == null) return;
        boolean call = "call".equals(currentType);
        answerControl.setVisibility(call && answerAction != null ? android.view.View.VISIBLE : android.view.View.GONE);
        declineControl.setVisibility(call && declineAction != null ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    private void sendCallAction(PendingIntent action) {
        if (action == null) return;
        try { action.send(); } catch (PendingIntent.CanceledException ignored) {}
        handler.removeCallbacks(dismiss);
        handler.postDelayed(dismiss, 1000);
    }

    private void animateWidth(int from, int to, long duration, Runnable endAction) {
        if (widthAnimator != null) widthAnimator.cancel();
        widthAnimator = ValueAnimator.ofInt(from, to);
        widthAnimator.setDuration(duration);
        widthAnimator.setInterpolator(to > from
            ? new android.view.animation.OvershootInterpolator(0.55f)
            : new DecelerateInterpolator());
        widthAnimator.addUpdateListener(animation -> {
            if (island == null || params == null) return;
            params.width = (Integer) animation.getAnimatedValue();
            try {
                wm.updateViewLayout(island, params);
                updateCornerRadius();
            } catch (Exception ignored) {}
        });
        if (endAction != null) widthAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (widthAnimator == animation) endAction.run();
            }
        });
        widthAnimator.start();
    }

    private void updateCornerRadius() {
        if (island == null || islandBackground == null) return;
        int height = island.getHeight();
        if (height > 0) islandBackground.setCornerRadius(height / 2f);
    }

    private void applyDimensions() {
        if (island == null || params == null) return;
        if (widthAnimator == null || !widthAnimator.isRunning()) {
            params.width = island.getVisibility() == android.view.View.VISIBLE
                ? dp(islandLength) : dp(48);
            wm.updateViewLayout(island, params);
        }
        island.setScaleX(islandSize / 100f);
        island.setScaleY(islandSize / 100f);
        island.post(this::updateCornerRadius);
    }

    private void hideIsland() {
        if (island == null || island.getVisibility() != android.view.View.VISIBLE) return;
        if (widthAnimator != null) widthAnimator.cancel();
        contentLayout.animate().alpha(0f).setDuration(120).start();
        int currentWidth = params.width;
        animateWidth(currentWidth, dp(48), 300, () -> {
            if (island != null) {
                island.setVisibility(android.view.View.GONE);
                island.setAlpha(1f);
                island.setScaleX(islandSize / 100f);
                island.setScaleY(islandSize / 100f);
                contentLayout.setVisibility(android.view.View.INVISIBLE);
            }
        });
    }

    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(battery); } catch (Exception ignored) {}
        if (wm != null && island != null) {
            try { wm.removeView(island); } catch (Exception ignored) {}
        }
        island = null;
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
