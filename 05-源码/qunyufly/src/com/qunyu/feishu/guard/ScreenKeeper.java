package com.qunyu.feishu.guard;

import android.content.Context;
import android.os.PowerManager;

import java.io.File;
import java.io.FileOutputStream;

/**
 * 远控期间用 WakeLock 保持亮屏，并临时放宽超时兜底；
 * 远控结束（引用计数归零）后必须：释放 WakeLock → 恢复自动熄屏（不超过 30 秒）→ 熄灭屏幕。
 * 若指令本身明确要求「屏幕常亮 / 恢复锁屏 N 秒」，则保留指令设置，不强行覆盖。
 */
public class ScreenKeeper {
    public static final int REMOTE_TIMEOUT_MS = 600000; // 操作期间兜底 10 分钟
    public static final int AFTER_TIMEOUT_MS = 30000;   // 远控结束后恢复到的自动熄屏时间：30 秒
    private static final long STALE_MS = 180000;        // 超过 3 分钟未归零视为泄漏，自动收尾

    private static int refs = 0;
    private static long lastBeginAt = 0;
    private static boolean explicit = false;
    private static PowerManager.WakeLock brightLock = null;

    public static int currentTimeout() {
        String s = Root.exec("settings get system screen_off_timeout").out.trim();
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 30000;
        }
    }

    public static void setTimeout(int ms) {
        Root.exec("timeout 6 settings put system screen_off_timeout " + ms);
    }

    /** 指令显式设置了屏幕常亮 / 恢复锁屏时间：本次远控结束时不覆盖它 */
    public static synchronized void markExplicit() {
        explicit = true;
    }

    public static synchronized void begin(Context ctx, GuardPrefs prefs) {
        long now = System.currentTimeMillis();
        if (refs > 0 && now - lastBeginAt > STALE_MS) {
            // 上一次远控的引用计数泄漏（例如拍照页异常退出），先收尾再重新开始
            refs = 0;
            finalizeKeep(prefs);
        }
        if (refs == 0) {
            lastBeginAt = now;
            // 先亮屏（PowerManager WakeLock，不依赖 root），再改超时；否则熄屏时 root 调用可能阻塞，
            // 悬浮窗会在黑屏上弹出而用户根本看不到。
            acquireBright(ctx);
            int cur = currentTimeout();
            if (prefs.savedTimeout() <= 0 && cur != 0) {
                // 即使原值是 30 分钟等较长值也记录下来，结束时统一压回 30 秒
                prefs.setSavedTimeout(cur);
            }
            if (cur != 0) setTimeout(REMOTE_TIMEOUT_MS);
        }
        refs++;
    }

    public static synchronized void end(Context ctx, GuardPrefs prefs) {
        if (refs <= 0) return;
        refs--;
        if (refs == 0) finalizeKeep(prefs);
    }

    /** 定时体检时调用：清理泄漏的引用计数，防止屏幕一直亮着 */
    public static synchronized void sweep(Context ctx, GuardPrefs prefs) {
        if (refs <= 0) return;
        if (System.currentTimeMillis() - lastBeginAt > STALE_MS) {
            refs = 0;
            finalizeKeep(prefs);
        }
    }

    private static void finalizeKeep(GuardPrefs prefs) {
        releaseBright();
        try {
            // 远控结束：撤掉「持续解冻 + 亮屏」哨兵，让 root 看门狗停止解冻/亮屏
            new File("/sdcard/Android/data/com.qunyu.feishu/files/qy_active").delete();
            new File("/sdcard/Android/data/com.qunyu.feishu/files/qy_wake").delete();
        } catch (Throwable ignored) {}
        int saved = prefs.savedTimeout();
        prefs.setSavedTimeout(0);
        if (explicit) {
            explicit = false;
            return; // 指令明确设置了常亮 / 指定锁屏秒数
        }
        int cur = currentTimeout();
        if (cur == 0) return; // 之前就是「永不锁屏」模式，保持用户原设置
        int target = (saved > 0 && saved < AFTER_TIMEOUT_MS) ? saved : AFTER_TIMEOUT_MS;
        setTimeout(target);
        sleepNow();
    }

    /** 熄灭屏幕（仅在屏幕当前点亮时发送电源键，避免把已熄灭的屏幕点亮） */
    public static void sleepNow() {
        try {
            String w = Root.exec("dumpsys power | grep -E 'mWakefulness='").out;
            if (w != null && w.contains("Awake")) {
                Root.exec("sleep 0.4; input keyevent 26");
            }
        } catch (Throwable ignored) {}
    }

    /** 服务重启时兜底恢复（防止进程被杀导致超时未还原） */
    public static synchronized void restore(GuardPrefs prefs) {
        if (refs > 0) return;
        int saved = prefs.savedTimeout();
        int cur = currentTimeout();
        if (saved > 0) {
            prefs.setSavedTimeout(0);
            setTimeout(saved > 0 && saved < AFTER_TIMEOUT_MS ? saved : AFTER_TIMEOUT_MS);
        } else if (cur >= REMOTE_TIMEOUT_MS) {
            setTimeout(AFTER_TIMEOUT_MS);
        }
    }

    private static void acquireBright(Context ctx) {
        try {
            // ColorOS 代理并丢弃本应用 WakeLock，且熄屏时 Magisk 被冻结会导致 su 卡住；
            // 写哨兵文件让 root 看门狗脚本（不经过 su 授权、不拉起任何 Activity）静默点亮屏幕。
            File dir = ctx.getExternalFilesDir(null);
            if (dir == null) dir = new File("/sdcard/Android/data/" + ctx.getPackageName() + "/files");
            if (dir.exists() || dir.mkdirs()) {
                FileOutputStream fos = new FileOutputStream(new File(dir, "qy_wake"));
                fos.write("1".getBytes());
                fos.close();
                // qy_active：远控执行期间持续存在，root 看门狗每秒解冻一次本应用（ColorOS HANS 亮屏后约 8 秒
                // 就会再次冻结进程，导致自动解锁/等待短信确认弹窗期间卡死）
                FileOutputStream aos = new FileOutputStream(new File(dir, "qy_active"));
                aos.write("1".getBytes());
                aos.close();
            }
        } catch (Throwable ignored) {}
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            releaseBright();
            brightLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "QunyuFeishu:Remote");
            brightLock.setReferenceCounted(false);
            brightLock.acquire();
        } catch (Exception ignored) {
        }
    }

    private static void releaseBright() {
        try {
            if (brightLock != null && brightLock.isHeld()) brightLock.release();
        } catch (Exception ignored) {
        }
        brightLock = null;
    }
}
