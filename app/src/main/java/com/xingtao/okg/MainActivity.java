package com.xingtao.okg;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView status;
    private static final int OVERLAY_REQ = 410;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 36, 28, 28);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(0xFF101114);

        TextView title = new TextView(this);
        title.setText("OKg 灵动岛");
        title.setTextSize(28);
        title.setTextColor(0xFFFFFFFF);
        root.addView(title);

        TextView intro = new TextView(this);
        intro.setText("为手机顶部添加动态胶囊。首次使用需要授予悬浮窗权限；通知预览需要单独开启通知读取权限。");
        intro.setTextSize(15);
        intro.setTextColor(0xFFCCCCCC);
        intro.setPadding(0, 18, 0, 24);
        root.addView(intro);

        Button permission = new Button(this);
        permission.setText("授予悬浮窗权限");
        permission.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
                startActivityForResult(i, OVERLAY_REQ);
            } else startIsland();
        });
        root.addView(permission);

        Button notification = new Button(this);
        notification.setText("开启通知读取权限");
        notification.setOnClickListener(v -> startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));
        root.addView(notification);

        Button start = new Button(this);
        start.setText("启动灵动岛");
        start.setOnClickListener(v -> startIsland());
        root.addView(start);

        Button stop = new Button(this);
        stop.setText("关闭灵动岛");
        stop.setOnClickListener(v -> stopService(new Intent(this, IslandService.class)));
        root.addView(stop);

        status = new TextView(this);
        status.setTextColor(0xFF9BE7B0);
        status.setTextSize(13);
        status.setPadding(0, 22, 0, 0);
        root.addView(status);
        setContentView(root);
        refresh();
    }

    private void startIsland() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            status.setText("请先授予悬浮窗权限。");
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(new Intent(this, IslandService.class));
        else startService(new Intent(this, IslandService.class));
        status.setText("灵动岛服务已启动。");
    }

    private void refresh() {
        boolean allowed = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        status.setText(allowed ? "悬浮窗权限：已允许" : "悬浮窗权限：尚未允许");
    }

    @Override protected void onResume() { super.onResume(); refresh(); }
}
