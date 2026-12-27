package com.qunyu.feishu.lite.core;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;


import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 应用通知监听（参考 SmsForwarder 的 NotificationService）：
 * 提取标题 / 正文 / 应用名 → 交给 Forwarder（是否转发由规则里的应用范围与匹配条件决定）。
 */
public class NotifyListener extends NotificationListenerService {
    private static final Map<String, Long> RECENT = Collections.synchronizedMap(new LinkedHashMap<String, Long>());

    public static volatile boolean connected = false;

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        connected = true;
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        connected = false;
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                requestRebind(new ComponentName(this, NotifyListener.class));
            } catch (Throwable ignored) {}
        }
    }

    public static void requestRebindNow(Context ctx) {
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                requestRebind(new ComponentName(ctx, NotifyListener.class));
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null || sbn.getNotification() == null) return;
            String pkg = sbn.getPackageName();
            if (pkg == null || getPackageName().equals(pkg)) return;
            Notification n = sbn.getNotification();
            if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            Bundle extras = n.extras;
            if (extras == null) return;

            String title = str(extras.getCharSequence(Notification.EXTRA_TITLE));
            String text = str(extras.getCharSequence(Notification.EXTRA_TEXT));
            String big = str(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (!big.isEmpty()) text = big;
            if (text.isEmpty() && n.tickerText != null) text = n.tickerText.toString();
            if (title.isEmpty() && text.isEmpty()) return;

            long post = sbn.getPostTime() > 0 ? sbn.getPostTime() : System.currentTimeMillis();
            String key = pkg + "|" + title + "|" + text;
            synchronized (RECENT) {
                Long last = RECENT.get(key);
                if (last != null && Math.abs(post - last) < 1500) return;
                RECENT.put(key, post);
                if (RECENT.size() > 80) {
                    java.util.Iterator<String> it = RECENT.keySet().iterator();
                    if (it.hasNext()) { it.next(); it.remove(); }
                }
            }

            Model.Msg m = new Model.Msg();
            m.type = Model.NOTIFY;
            m.pkg = pkg;
            m.appName = appLabel(pkg);
            m.from = pkg;
            m.title = title;
            m.content = text;
            m.time = post;
            // 验证码助手：企业微信 / 短信 App / 任意转发软件的通知里出现验证码时，弹出「一键填充」
            try { CodeFill.onIncoming(getApplicationContext(), m); } catch (Throwable ignored) {}
            Forwarder.dispatch(getApplicationContext(), m);
        } catch (Throwable ignored) {}
    }

    private static String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence label = pm.getApplicationLabel(ai);
            return label == null ? pkg : label.toString();
        } catch (Throwable t) {
            return pkg;
        }
    }
}
