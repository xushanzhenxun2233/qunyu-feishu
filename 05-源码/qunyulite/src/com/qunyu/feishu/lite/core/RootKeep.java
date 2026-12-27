package com.qunyu.feishu.lite.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import android.util.Log;

/**
 * 主力机轻量版的 Root 后台保活（不做常驻服务、不做定时轮询）。
 *
 * 轻量版靠静态广播被唤醒，进程被杀本身不影响转发；但厂商省电策略会阻止广播拉起进程，
 * 因此用 root 把应用放进后台运行 / 电池 / 免冻结白名单，只在首启、开机与手动点击时执行一次。
 */
public final class RootKeep {
    public static final String PKG = "com.qunyu.feishu.lite";
    private static final String LISTENER = PKG + "/" + PKG + ".core.NotifyListener";
    private static volatile Boolean cached;
    private static volatile boolean busy = false;

    private RootKeep() {}

    private static SharedPreferences sp(Context c) {
        return c.createDeviceProtectedStorageContext().getSharedPreferences("qy_root", Context.MODE_PRIVATE);
    }

    /** 缓存的 root 状态（不阻塞 UI，未检测时返回 false） */
    public static boolean cachedRoot() {
        Boolean b = cached;
        return b != null && b;
    }

    /** 后台线程调用：检测 root 并缓存 */
    public static boolean check() {
        Root.Result r = Root.exec("id");
        boolean ok = r.ok() && r.out != null && r.out.contains("uid=0");
        cached = ok;
        return ok;
    }

    public static long lastFix(Context c) { return sp(c).getLong("last_fix", 0); }

    private static void setLastFix(Context c, long t) {
        sp(c).edit().putLong("last_fix", t).apply();
    }

    /** 一次性补齐权限与白名单；返回可直接展示的结果文本 */
    public static String fix(Context c) {
        final Context app = c.getApplicationContext();
        String cmd =
                "for p in android.permission.RECEIVE_SMS android.permission.SEND_SMS " +
                "android.permission.READ_PHONE_STATE android.permission.READ_CALL_LOG " +
                "android.permission.READ_CONTACTS android.permission.POST_NOTIFICATIONS; do " +
                "pm grant " + PKG + " $p >/dev/null 2>&1; done; " +
                "cmd notification allow_listener " + LISTENER + " >/dev/null 2>&1; " +
                "cmd appops set " + PKG + " RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1; " +
                "cmd appops set " + PKG + " START_FOREGROUND allow >/dev/null 2>&1; " +
                "cmd appops set " + PKG + " SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1; " +
                "dumpsys deviceidle whitelist +" + PKG + " >/dev/null 2>&1; " +
                // ColorOS / 一加 HANS 免冻结白名单（无效时不影响其它项）
                "cur=$(settings get secure no_frozen 2>/dev/null); " +
                "[ \"$cur\" = \"null\" ] && cur=\"\"; " +
                "case \"$cur\" in *" + PKG + "*) ;; *) " +
                "settings put secure no_frozen \"${cur:+$cur,}" + PKG + "\" >/dev/null 2>&1 ;; esac; " +
                "echo FIXED";
        Log.i("QyRoot", "fix start");
        Root.Result r = Root.exec(cmd);
        Log.i("QyRoot", "fix rc=" + r.code + " out=" + (r.out == null ? "" : r.out.trim()));
        boolean ok = r.out != null && r.out.contains("FIXED");
        String detail = r.out == null ? "" : r.out.trim();
        if (ok) {
            cached = true;
            setLastFix(app, System.currentTimeMillis());
            return "Root 白名单已修复";
        }
        cached = false;
        return "Root 授权失败（" + (r.code == -3 ? "su 不可用" : detail.isEmpty() ? "rc=" + r.code : detail) + "）";
    }

    /** 异步执行修复，完成后回到主线程回调（回调可为空） */
    public static void fixAsync(final Context c, final Runnable done) {
        if (busy) return;
        busy = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try { fix(c); } catch (Throwable t) { cached = false; }
                finally { busy = false; }
                if (done != null) {
                    try {
                        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
                        h.post(done);
                    } catch (Throwable ignored) {}
                }
            }
        }, "qy-root-fix").start();
    }

    public static String statusText(Context c) {
        long t = lastFix(c);
        if (t <= 0) return "最近 Root 修复：尚未执行";
        return "最近 Root 修复：" + Repo.agoText(t);
    }
}
