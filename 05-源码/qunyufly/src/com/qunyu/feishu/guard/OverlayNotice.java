package com.qunyu.feishu.guard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.qunyu.feishu.R;
import com.qunyu.feishu.ui.Qy;
import com.qunyu.feishu.ui.QyTheme;

/**
 * 远控指令执行前的悬浮窗提醒：在被控手机屏幕顶部弹出 MD3 风格卡片，
 * 告知即将执行的指令，约 1 秒后才真正执行。
 * 未授予悬浮窗权限时自动降级为高优先级通知。
 */
public final class OverlayNotice {
    private static final String CHANNEL = "qy_guard_notice";
    private static final int NOTI_ID = 9001;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static View current;

    private OverlayNotice() {}

    /** 纯 TYPE_APPLICATION_OVERLAY 轻提示：绝不启动 Activity、不把主程序拉到前台 */
    public static void show(Context ctx, String title, String text, long stayMs) {
        final Context app = ctx.getApplicationContext();
        final String t = title == null ? "" : title;
        final String s = text == null ? "" : text;
        main.post(new Runnable() {
            @Override
            public void run() {
                try { showOverlay(app, t, s, stayMs); }
                catch (Throwable ignored) { notifyFallback(app, t, s); }
            }
        });
    }

    /** 构造 MD3 提醒卡片 */
    public static LinearLayout buildCard(Context app, String title, String text) {
        QyTheme.init(app);
        LinearLayout card = new LinearLayout(app);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(QyTheme.scHigh);
        bg.setCornerRadius(Qy.dp(20));
        bg.setStroke(Math.max(1, Qy.dp(1)), QyTheme.outlineVariant);
        card.setBackground(bg);
        card.setPadding(Qy.dp(14), Qy.dp(12), Qy.dp(18), Qy.dp(12));
        card.setElevation(Qy.dp(8));

        FrameLayout badge = Qy.badge(app, R.drawable.ic_bolt, QyTheme.primaryContainer, QyTheme.onPrimaryContainer, 40);
        card.addView(badge);

        LinearLayout col = new LinearLayout(app);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = Qy.dp(12);
        card.addView(col, cp);

        TextView t1 = Qy.tv(app, "群玉飞书 · " + title, 12, QyTheme.primary, 1);
        col.addView(t1);
        TextView t2 = Qy.tv(app, text, 15, QyTheme.onSurface, 1);
        t2.setMaxLines(2);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p2.topMargin = Qy.dp(2);
        col.addView(t2, p2);
        TextView t3 = Qy.tv(app, "远程指令即将执行…", 12, QyTheme.onSurfaceVariant, 0);
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p3.topMargin = Qy.dp(2);
        col.addView(t3, p3);
        return card;
    }

    private static void showOverlay(Context app, String title, String text, long stayMs) {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(app)) {
            notifyFallback(app, title, text);
            return;
        }
        WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) {
            notifyFallback(app, title, text);
            return;
        }
        removeNow(wm);
        LinearLayout card = buildCard(app, title, text);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
        lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        lp.format = PixelFormat.TRANSLUCENT;
        // 锁屏时也要能看到悬浮窗（配合 ScreenKeeper 先点亮屏幕）
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = Qy.dp(56);
        int screenW = app.getResources().getDisplayMetrics().widthPixels;
        lp.width = Math.min(screenW - Qy.dp(28), Qy.dp(400));
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
        wm.addView(card, lp);
        current = card;

        card.setAlpha(0f);
        card.setTranslationY(-Qy.dp(24));
        card.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(new DecelerateInterpolator()).start();

        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (current == card) hideOverlay(app, card);
            }
        }, Math.max(800, stayMs));
    }

    private static void hideOverlay(Context app, View card) {
        card.animate().alpha(0f).translationY(-Qy.dp(16)).setDuration(200).withEndAction(new Runnable() {
            @Override
            public void run() {
                removeNow((WindowManager) app.getSystemService(Context.WINDOW_SERVICE));
            }
        }).start();
    }

    private static void removeNow(WindowManager wm) {
        View v = current;
        current = null;
        if (v != null && wm != null) {
            try { wm.removeViewImmediate(v); } catch (Throwable ignored) {}
        }
    }

    private static void notifyFallback(Context app, String title, String text) {
        try {
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "远程指令提醒", NotificationManager.IMPORTANCE_HIGH);
                ch.setShowBadge(true);
                nm.createNotificationChannel(ch);
            }
            Intent i = new Intent(app, com.qunyu.feishu.ui.MainActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(app, 0, i, flags);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(app, CHANNEL);
            else b = new Notification.Builder(app);
            b.setSmallIcon(R.drawable.ic_stat_qy)
                    .setContentTitle("群玉飞书 · " + title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            nm.notify(NOTI_ID, b.build());
        } catch (Throwable ignored) {}
    }
}
