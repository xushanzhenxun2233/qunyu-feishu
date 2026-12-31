package com.qunyu.feishu.lite.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * 主力机轻量版的 Root 后台白名单（可选增强，不做常驻服务、不做定时轮询、不拉起界面）。
 *
 * 轻量版靠静态广播 / 通知监听被系统唤醒，不依赖 Root 也能正常转发；
 * Root 只用于把应用放进后台运行 / 电池 / 免冻结白名单，减少被厂商省电策略拦截的概率。
 * 重要：Root 只在用户主动点击「Root 增强」时申请一次，启动 / 开机都不会自动调用 su，
 * 因此不会出现「每次打开都弹未授予 Root 权限」的提示。
 */
public final class RootKeep {
    public static final String PKG = "com.qunyu.feishu.lite";
    private static final String LISTENER = PKG + "/" + PKG + ".core.NotifyListener";
    /** 旧版（1.0.0）每 60 秒 am start 拉起前台的看门狗脚本路径，升级后一次性清理 */
    private static final String LEGACY_SCRIPT = "/data/adb/service.d/qy_lite_keepalive.sh";
    private static final String KEY_CLEANED = "legacy_cleaned";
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

    /**
     * 清理旧版 1.0.0 部署的进程守护脚本：
     * 该脚本每 60 秒执行一次 am start，进程被杀后会把主界面直接拉到前台，是「自动跳前台」的根因。
     * 这里按 pidfile + /proc 命令行双重匹配杀掉看门狗进程，再删除脚本、pidfile 与日志。
     */
    private static final String CMD_CLEAN_LEGACY =
            "pidf=/data/local/tmp/qy_lite_keepalive.pid; " +
            "old=$(cat $pidf 2>/dev/null); " +
            "if [ -n \"$old\" ] && [ -d \"/proc/$old\" ]; then " +
            "{ tr '\\0' ' ' < /proc/$old/cmdline; } 2>/dev/null | grep -q 'service.d/qy_lite_keepalive.sh' && kill -9 $old >/dev/null 2>&1; fi; " +
            "for d in /proc/[0-9]*; do p=${d#/proc/}; [ \"$p\" = \"$$\" ] && continue; " +
            "c=$({ tr '\\0' ' ' < $d/cmdline; } 2>/dev/null); " +
            "case \"$c\" in *service.d/qy_lite_keepalive.sh*) case \"$c\" in *\" -c \"*) ;; *) kill -9 $p >/dev/null 2>&1 ;; esac ;; esac; " +
            "done; " +
            "rm -f " + LEGACY_SCRIPT + " /data/local/tmp/qy_lite_keepalive.pid /data/local/tmp/qy_lite_keepalive.log; " +
            "echo CLEANED";

    /**
     * 升级到新版后的一次性清理（异步，不弹任何界面）。
     * 只有旧版曾经成功执行过 Root 修复（last_fix &gt; 0，说明守护脚本确实被部署过、且 Root 已授权）才会调用 su，
     * 其余情况直接跳过，避免无意义的 Root 授权提示。
     */
    public static void cleanupLegacyAsync(final Context c) {
        final Context app = c.getApplicationContext();
        final SharedPreferences p = sp(app);
        if (p.getBoolean(KEY_CLEANED, false)) return;
        if (p.getLong("last_fix", 0) <= 0) {
            // 从未部署过守护脚本，无需清理
            p.edit().putBoolean(KEY_CLEANED, true).apply();
            return;
        }
        if (busy) return;
        busy = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    Root.Result r = Root.exec(CMD_CLEAN_LEGACY);
                    ok = r.out != null && r.out.contains("CLEANED");
                    Log.i("QyRoot", "cleanup legacy rc=" + r.code + " ok=" + ok + " out=" + (r.out == null ? "" : r.out.trim()));
                } catch (Throwable t) {
                    Log.w("QyRoot", "cleanup legacy failed: " + t);
                } finally {
                    busy = false;
                }
                // 无论成败都只尝试这一次：失败（如 Root 已被撤销）也不再每次启动重复弹授权提示
                p.edit().putBoolean(KEY_CLEANED, true).apply();
                if (ok) cached = true;
            }
        }, "qy-root-clean").start();
    }

    /** 用户主动点击「Root 增强」时执行：补齐权限 / 白名单，并顺手清理旧版看门狗；返回结果文本 */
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
                // 旧版看门狗（每 60 秒 am start 拉起前台）一并移除，不再部署任何守护脚本
                CMD_CLEAN_LEGACY + "; " +
                "echo FIXED";
        Log.i("QyRoot", "fix start");
        Root.Result r = Root.exec(cmd);
        Log.i("QyRoot", "fix rc=" + r.code + " out=" + (r.out == null ? "" : r.out.trim()));
        boolean ok = r.out != null && r.out.contains("FIXED");
        String detail = r.out == null ? "" : r.out.trim();
        if (ok) {
            cached = true;
            setLastFix(app, System.currentTimeMillis());
            sp(app).edit().putBoolean(KEY_CLEANED, true).apply();
            return "已写入后台白名单";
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
        if (t <= 0) return "Root 增强：未启用（可选，不影响普通转发）";
        return "最近 Root 白名单写入：" + Repo.agoText(t);
    }
}
