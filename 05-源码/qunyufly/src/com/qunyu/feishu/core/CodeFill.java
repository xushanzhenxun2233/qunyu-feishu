package com.qunyu.feishu.core;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.qunyu.feishu.R;
import com.qunyu.feishu.guard.Root;
import com.qunyu.feishu.ui.MainActivity;
import com.qunyu.feishu.ui.Qy;
import com.qunyu.feishu.ui.QyTheme;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 验证码助手：从本机短信 / 双机互传来的短信里识别验证码，
 * 自动复制到剪贴板，并给出「一键填充」通知与悬浮气泡。
 * 点击后优先用 root 执行 input text 直接注入当前焦点输入框（等效系统自动填充体验），
 * 无 root 时剪贴板仍可用，长按输入框粘贴即可。
 */
public final class CodeFill {
    public static final String ACTION_FILL = "com.qunyu.feishu.action.FILL_CODE";
    public static final String EXTRA_CODE = "code";
    public static final String CH_CODE = "qy_code";
    private static final int NOTI_ID = 9101;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static View bubble;

    private static final String[] KEYS = {
            "验证码", "校验码", "动态码", "动态密码", "一次性密码", "确认码", "安全码",
            "verification code", "verify code", "one-time", "otp", "code"
    };
    private static final Pattern NEAR = Pattern.compile(
            "(?:验证码|校验码|动态码|动态密码|一次性密码|确认码|安全码|verification|verify|one.?time|otp|code|口令)"
                    + "[^0-9]{0,16}?([0-9]{4,8})(?![0-9])", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIGITS = Pattern.compile("(?<![0-9])([0-9]{4,8})(?![0-9])");

    private CodeFill() {}

    /** 从一段文本里提取验证码，未识别到返回空串 */
    public static String extract(String text) {
        if (text == null || text.isEmpty()) return "";
        Matcher near = NEAR.matcher(text);
        if (near.find()) return near.group(1);
        String low = text.toLowerCase();
        boolean key = false;
        for (String k : KEYS) if (low.contains(k)) { key = true; break; }
        if (!key) return "";
        Matcher d = DIGITS.matcher(text);
        if (d.find()) return d.group(1);
        return "";
    }

    /** 收到消息时调用；识别到验证码并展示填充入口时返回 true */
    public static boolean onIncoming(Context ctx, Model.Msg m) {
        if (m == null) return false;
        final Context app = ctx.getApplicationContext();
        if (!Repo.get(app).codeFill()) return false;
        if (!Model.SMS.equals(m.type) && !Model.NOTIFY.equals(m.type)) return false;
        final String code = extract((m.title == null ? "" : m.title) + "\n" + (m.content == null ? "" : m.content));
        if (code.isEmpty()) return false;
        String src = m.from == null ? "" : m.from;
        final String from = src.isEmpty() ? "本机短信" : "来自 " + src;
        final String body = m.content == null ? "" : m.content;
        Repo.get(app).setLastCode(code);
        main.post(new Runnable() {
            @Override
            public void run() {
                try {
                    copy(app, code);
                    notifyCode(app, code, from, body);
                    showBubble(app, code);
                } catch (Throwable ignored) {}
            }
        });
        return true;
    }

    private static void copy(Context c, String code) {
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("验证码", code));
        } catch (Throwable ignored) {}
    }

    private static PendingIntent fillIntent(Context c, String code) {
        Intent i = new Intent(c, CodeFillReceiver.class).setAction(ACTION_FILL).putExtra(EXTRA_CODE, code);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, (int) (System.currentTimeMillis() & 0x7fffffff), i, flags);
    }

    private static void notifyCode(Context app, String code, String from, String body) {
        NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Intent open = new Intent(app, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(app, 1, open, flags);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(app, CH_CODE);
        else b = new Notification.Builder(app);
        b.setSmallIcon(R.drawable.ic_stat_qy)
                .setContentTitle("验证码 " + code + " · 已复制")
                .setContentText(from + " · 点「一键填充」直接填入当前输入框")
                .setStyle(new Notification.BigTextStyle().bigText(from + "\n" + body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(Notification.PRIORITY_HIGH);
        try {
            Notification.Action a = new Notification.Action.Builder(R.drawable.ic_bolt,
                    "一键填充 " + code, fillIntent(app, code)).build();
            b.addAction(a);
        } catch (Throwable ignored) {}
        nm.notify(NOTI_ID, b.build());
    }

    /** 顶部可点击的悬浮气泡，8 秒后自动消失 */
    private static void showBubble(final Context app, final String code) {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(app)) return;
        final WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) return;
        removeBubble(app);
        QyTheme.init(app);

        LinearLayout card = new LinearLayout(app);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(QyTheme.scHigh);
        bg.setCornerRadius(Qy.dp(20));
        bg.setStroke(Math.max(1, Qy.dp(1)), QyTheme.outlineVariant);
        card.setBackground(bg);
        card.setPadding(Qy.dp(14), Qy.dp(12), Qy.dp(14), Qy.dp(12));
        card.setElevation(Qy.dp(8));
        card.addView(Qy.badge(app, R.drawable.ic_bolt, QyTheme.primaryContainer, QyTheme.onPrimaryContainer, 40));
        LinearLayout col = new LinearLayout(app);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = Qy.dp(12);
        card.addView(col, cp);
        TextView t1 = Qy.tv(app, "群玉飞书 · 验证码助手", 12, QyTheme.primary, 1);
        col.addView(t1);
        TextView t2 = Qy.tv(app, code + "　点此一键填充", 16, QyTheme.onSurface, 1);
        col.addView(t2);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                removeBubble(app);
                fill(app, code);
            }
        });

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
        lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        lp.format = PixelFormat.TRANSLUCENT;
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = Qy.dp(56);
        int w = app.getResources().getDisplayMetrics().widthPixels;
        lp.width = Math.min(w - Qy.dp(28), Qy.dp(400));
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
        try {
            wm.addView(card, lp);
            bubble = card;
            main.postDelayed(new Runnable() {
                @Override
                public void run() { removeBubble(app); }
            }, 8000);
        } catch (Throwable ignored) {}
    }

    private static void removeBubble(Context app) {
        try {
            View v = bubble;
            bubble = null;
            if (v != null) ((WindowManager) app.getSystemService(Context.WINDOW_SERVICE)).removeView(v);
        } catch (Throwable ignored) {}
    }

    /** 一键填充：剪贴板 + root 注入当前焦点输入框 */
    public static void fill(final Context ctx, final String code) {
        if (code == null || !code.matches("[0-9]{4,8}")) return;
        final Context app = ctx.getApplicationContext();
        // 先给即时反馈（复制 + 收起通知与气泡），root 注入放到后台线程，避免 su 等待授权时卡住反馈
        main.post(new Runnable() {
            @Override
            public void run() {
                copy(app, code);
                try {
                    NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null) nm.cancel(NOTI_ID);
                } catch (Throwable ignored) {}
                removeBubble(app);
            }
        });
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Root.Result r = Root.exec("input text " + code);
                    Log.i("QunyuFill", "inject rc=" + r.code + " out=" + r.out);
                    if (!r.ok()) {
                        // 退一步：部分 root 实现需要显式指定显示器
                        Root.Result r2 = Root.exec("input -d 0 text " + code);
                        Log.i("QunyuFill", "inject(-d 0) rc=" + r2.code);
                    }
                } catch (Throwable t) {
                    Log.w("QunyuFill", "inject failed: " + t);
                }
            }
        }, "qy-code-fill").start();
    }
}
