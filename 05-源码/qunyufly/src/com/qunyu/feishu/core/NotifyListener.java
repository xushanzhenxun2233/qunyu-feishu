package com.qunyu.feishu.core;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import com.qunyu.feishu.guard.Guard;
import com.qunyu.feishu.guard.GuardEngine;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
            if (pkg == null || Guard.PKG.equals(pkg)) return;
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

            // 回声抑制：本机自己发到回执通道的消息（例如帮助清单）会被企业微信再次通知，
            // 绝不能把它当成新指令执行，也不再转发，否则会循环触发拍照 / 重启等危险操作。
            String combined = title + "\n" + text;
            if (combined.contains(GuardEngine.REPLY_MARK)) return;

            // 平台远控指令：主力机通过企业微信 / 飞书 / 钉钉等通道发来「群玉飞书 QYCMD:指令」，
            // 旧手机收到对应 App 的通知后在这里执行，不再转发这条通知。来源应用必须与已启用的同类型通道匹配。
            // 一条通知里出现多条 QYCMD: 视为清单 / 转发内容，一律不执行，防止误触发。
            if (countCmdMarks(title) + countCmdMarks(text) > 1) return;
            String cmd = extractCommand(title, text);
            if (cmd != null) {
                if (allowCmdSource(pkg) && acceptCmdOnce(pkg, cmd)) {
                    executeCommandAsync(getApplicationContext(), pkg, appLabel(pkg), cmd);
                }
                return;
            }

            Model.Msg m = new Model.Msg();
            m.type = Model.NOTIFY;
            m.pkg = pkg;
            m.appName = appLabel(pkg);
            m.from = pkg;
            m.title = title;
            m.content = text;
            m.time = post;
            Forwarder.dispatch(getApplicationContext(), m);
        } catch (Throwable ignored) {}
    }

    // ---------------- 平台通道远控指令（企业微信 / 飞书 / 钉钉通知） ----------------

    private static final Map<String, Long> CMD_RECENT = Collections.synchronizedMap(new LinkedHashMap<String, Long>());

    /** 从通知文本中提取「QYCMD:指令」，没有标记返回 null */
    private static String extractCommand(String title, String text) {
        String[] parts = new String[]{title, text};
        for (String s : parts) {
            if (s == null) continue;
            int i = s.indexOf("QYCMD:");
            int len = 6;
            if (i < 0) { i = s.indexOf("QYCMD："); }
            if (i < 0) {
                String up = s.toUpperCase(Locale.US);
                i = up.indexOf("QYCMD:");
                if (i < 0) i = up.indexOf("QYCMD：");
            }
            if (i >= 0) {
                String cmd = s.substring(i + len).trim();
                if (!cmd.isEmpty()) return cmd;
            }
        }
        return null;
    }

    private static int countCmdMarks(String s) {
        if (s == null || s.isEmpty()) return 0;
        int n = 0, idx = 0;
        while ((idx = s.indexOf("QYCMD:", idx)) >= 0) { n++; idx += 6; }
        idx = 0;
        while ((idx = s.indexOf("QYCMD：", idx)) >= 0) { n++; idx += 6; }
        return n;
    }

    /** 通知来源应用对应的通道类型（仅 IM 类；邮件仍由 IMAP 收取，避免重复执行） */
    private static String channelTypeOf(String pkg) {
        if (pkg == null) return "";
        if ("com.tencent.wework".equals(pkg)) return "WECOM";
        if ("com.ss.android.lark".equals(pkg) || "com.larksuite.suite".equals(pkg)) return "FEISHU";
        if ("com.alibaba.android.rimet".equals(pkg)) return "DINGTALK";
        return "";
    }

    /** 只有本机配置并启用了同类型转发通道时，才信任该 App 的通知指令 */
    private boolean allowCmdSource(String pkg) {
        try {
            String type = channelTypeOf(pkg);
            if (type.isEmpty()) return false;
            List<Model.Channel> list = Repo.get(getApplicationContext()).channels();
            for (Model.Channel ch : list) {
                if (ch != null && ch.enabled && type.equals(ch.type)) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /** 同一 App 重复推送同一条指令通知时只执行一次（10 秒内去重） */
    private static boolean acceptCmdOnce(String pkg, String cmd) {
        long now = System.currentTimeMillis();
        String key = pkg + "|" + cmd;
        synchronized (CMD_RECENT) {
            Long last = CMD_RECENT.get(key);
            if (last != null && now - last < 10000) return false;
            CMD_RECENT.put(key, now);
            if (CMD_RECENT.size() > 50) {
                java.util.Iterator<String> it = CMD_RECENT.keySet().iterator();
                if (it.hasNext()) { it.next(); it.remove(); }
            }
        }
        return true;
    }

    private static void executeCommandAsync(final Context app, final String pkg, final String appName, final String cmd) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String reply = "";
                try {
                    reply = QyService.runCommand(app, cmd);
                } catch (Throwable t) {
                    reply = "指令执行失败: " + t;
                }
                try {
                    Model.Record rec = new Model.Record();
                    rec.time = System.currentTimeMillis();
                    rec.type = Model.NOTIFY;
                    rec.from = pkg;
                    rec.title = "平台远控指令";
                    rec.content = "指令：" + cmd + (reply == null || reply.isEmpty() || reply.startsWith("__SENT__") ? "" : "\n回执：" + reply);
                    rec.rule = "远程指令（平台通道）";
                    rec.channel = appName;
                    rec.ok = true;
                    rec.detail = "来自 " + appName + " 通知";
                    Repo.get(app).addRecord(rec);
                } catch (Throwable ignored) {}
            }
        }, "qy-notify-cmd").start();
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
