package com.qunyu.feishu.guard;

/** root 修复：重新授予运行时权限、通知监听授权、后台/前台运行 appops、悬浮窗、电池优化白名单，并重新加载服务。 */
public class Repair {
    public static String fixPermissions() {
        String pkg = Guard.PKG;
        String cmd =
                "for p in android.permission.RECEIVE_SMS android.permission.READ_SMS android.permission.SEND_SMS " +
                "android.permission.RECEIVE_MMS android.permission.READ_PHONE_STATE android.permission.READ_CONTACTS " +
                "android.permission.READ_CALL_LOG android.permission.CAMERA " +
                "android.permission.POST_NOTIFICATIONS; do " +
                "pm grant " + pkg + " $p >/dev/null 2>&1; done; " +
                "cmd notification allow_listener " + Guard.LISTENER_COMP + " >/dev/null 2>&1; " +
                "cmd appops set " + pkg + " RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1; " +
                "cmd appops set " + pkg + " START_FOREGROUND allow >/dev/null 2>&1; " +
                "cmd appops set " + pkg + " SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1; " +
                "dumpsys deviceidle whitelist +" + pkg + " >/dev/null 2>&1; " +
                "cmd appops set " + pkg + " RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1; " +
                // ColorOS / 一加 HANS 免冻结白名单（系统或其它模块可能改写，每次修复都补回）
                "cur=$(settings get secure no_frozen 2>/dev/null); [ \"$cur\" = \"null\" ] && cur=\"\"; " +
                "cur=$(echo \"$cur\" | sed 's/,,*/,/g; s/^,//; s/,$//'); " +
                "case \",$cur,\" in *," + pkg + ",*) ;; *) settings put secure no_frozen \"${cur:+$cur,}" + pkg + "\" >/dev/null 2>&1 ;; esac; " +
                // Magisk 管理器若被 ColorOS 冻结，熄屏后 su 会一直等授权导致 root 指令卡死
                "cur=$(settings get secure no_frozen 2>/dev/null); cur=$(echo \"$cur\" | sed 's/,,*/,/g; s/^,//; s/,$//'); " +
                "case \",$cur,\" in *,com.topjohnwu.magisk,*) ;; *) settings put secure no_frozen \"${cur:+$cur,}com.topjohnwu.magisk\" >/dev/null 2>&1 ;; esac; " +
                "dumpsys deviceidle whitelist +com.topjohnwu.magisk >/dev/null 2>&1; " +
                // 企业微信 / 飞书 / 钉钉若被冻结，平台下发的远控指令通知收不到
                "for im in com.tencent.wework com.ss.android.lark com.alibaba.android.rimet; do " +
                "cur=$(settings get secure no_frozen 2>/dev/null); cur=$(echo \"$cur\" | sed 's/,,*/,/g; s/^,//; s/,$//'); " +
                "case \",$cur,\" in *,$im,*) ;; *) settings put secure no_frozen \"${cur:+$cur,}$im\" >/dev/null 2>&1 ;; esac; " +
                "dumpsys deviceidle whitelist +$im >/dev/null 2>&1; " +
                "cmd appops set $im RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1; done; " +
                "echo FIXED";
        return Root.exec(cmd).out;
    }

    /** 让前台服务重新加载（重新注册电话监听、请求通知监听重连），不会杀死自身进程 */
    public static String restartForwarder() {
        Root.exec("am start-foreground-service -n " + Guard.PKG + "/.core.QyService -a " + Guard.ACTION_RELOAD);
        return "已重新加载";
    }

    public static String fullRepair() {
        String f = fixPermissions();
        String r = restartForwarder();
        return (f == null ? "" : f.trim()) + " / " + r;
    }

    /** root 看门狗脚本用：确保前台服务处于运行状态 */
    public static String ensureServiceCmd() {
        return "am start-foreground-service -n " + Guard.PKG + "/.core.QyService -a " + Guard.ACTION_START;
    }
}
