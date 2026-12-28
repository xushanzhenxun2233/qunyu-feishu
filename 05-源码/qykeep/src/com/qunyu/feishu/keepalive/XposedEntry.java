package com.qunyu.feishu.keepalive;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.TelephonyManager;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface.Chain;
import io.github.libxposed.api.XposedInterface.ExceptionMode;
import io.github.libxposed.api.XposedInterface.Hooker;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;

/**
 * 群玉飞书 · LSP 模块（libxposed API 102），一个模块三件事：
 *
 * 一、作用域 com.qunyu.feishu（应用进程内保活）
 *   - ActivityThread$H.handleMessage 异常兜底；ActivityThread.handleLowMemory 忽略低内存回调；记录进程拉起时间。
 *
 * 二、作用域 system（system_server 侧保活）
 *   - 拦截针对群玉飞书 pid 的 Process.killProcess / killProcessQuiet / killProcessGroup；
 *   - 拦截 ActivityManagerService.killBackgroundProcesses；forceStopPackage 仅记录。
 *
 * 三、作用域 com.android.systemui（开机自动输入 SIM 卡 PIN）
 *   - ColorOS：KeyguardSimPinView.checkSimPikOrPuk 前注入 mEntry；BaseKeyguardSimView.onResume 后自动提交一次；
 *   - AOSP 兜底：KeyguardSimPinViewController / KeyguardSimPinView.checkPin；
 *   - PIN 从主程序 ContentProvider（content://com.qunyu.feishu.guard/sim）读取 pin/auto，主程序未安装 / 未解锁时用本地缓存；
 *     auto=0 时清除缓存并停止自动输入（总开关在「设置 → 保活与远控 → SIM PIN 自动解锁」，本地开机 / 重启 / 远程重启统一生效）；
 *   - 每次开机只尝试一次，防止 SIM 卡被锁。
 */
public class XposedEntry extends XposedModule {

    private static final String TAG = "QunyuKeep";
    private static final String TARGET = "com.qunyu.feishu";
    private static final String SYSTEMUI = "com.android.systemui";

    private static final String SIM_DEFAULT = "";
    private static final String SIM_URI = "content://com.qunyu.feishu.guard/sim";
    private static final String SIM_CACHE = "qy_sim_pin.dat";
    private static final String SIM_FLAG_PREFIX = "qy_sim_tried_";
    private static final byte[] SIM_KEY = {
            0x51, 0x79, 0x2e, 0x53, 0x49, 0x4d, 0x78, 0x37,
            0x23, 0x6b, 0x32, 0x50, 0x39, 0x21, 0x61, 0x51
    };

    private final AtomicBoolean mInstalled = new AtomicBoolean(false);
    private final AtomicBoolean mTriedInProcess = new AtomicBoolean(false);
    private volatile boolean mInKillHook = false;
    private volatile File mDeFiles;

    /* ---------------- libxposed 生命周期 ---------------- */

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        log("module loaded in process=" + param.getProcessName() + " systemServer=" + param.isSystemServer());
    }

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        dispatch(param.getPackageName(), param.getDefaultClassLoader());
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        dispatch(param.getPackageName(), param.getClassLoader());
    }

    private void dispatch(String pkg, ClassLoader cl) {
        if (cl == null) return;
        if (TARGET.equals(pkg)) {
            hookAppProcess(cl);
        } else if ("android".equals(pkg)) {
            hookSystemServer(cl);
        } else if (SYSTEMUI.equals(pkg)) {
            hookSystemUi(cl);
        }
    }

    /* ================= 一、应用进程内保活 ================= */

    private void hookAppProcess(ClassLoader cl) {
        if (!mInstalled.compareAndSet(false, true)) return;
        log("install app-process hooks in " + TARGET + " (api=" + safeApi() + " fw=" + safeFw() + ")");
        hookMainLooperCrashGuard(cl);
        hookLowMemory(cl);
        hookAppCreate(cl);
    }

    /** 主线程消息循环兜底：H.handleMessage 抛出的异常不再向上冒泡杀死进程 */
    private void hookMainLooperCrashGuard(ClassLoader cl) {
        Class<?> hClass = findClass(cl, "android.app.ActivityThread$H");
        if (hClass == null) return;
        for (final Method m : hClass.getDeclaredMethods()) {
            if (!"handleMessage".equals(m.getName()) || m.getParameterTypes().length != 1) continue;
            try {
                hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                    @Override
                    public Object intercept(Chain chain) throws Throwable {
                        try {
                            return chain.proceed();
                        } catch (Throwable t) {
                            log("swallow main-thread exception: " + t);
                            return null;
                        }
                    }
                });
                log("hooked ActivityThread$H.handleMessage");
            } catch (Throwable t) {
                log("hook handleMessage failed: " + t);
            }
        }
    }

    /** 低内存回调：忽略系统要求释放资源的请求，保住常驻服务与 IMAP IDLE 长连接 */
    private void hookLowMemory(ClassLoader cl) {
        Class<?> at = findClass(cl, "android.app.ActivityThread");
        if (at == null) return;
        for (final Method m : at.getDeclaredMethods()) {
            String n = m.getName();
            if ((!"handleLowMemory".equals(n) && !"handleTrimMemory".equals(n)) || m.getParameterTypes().length > 1) continue;
            try {
                hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                    @Override
                    public Object intercept(Chain chain) throws Throwable {
                        log("ignore " + chain.getExecutable().getName() + " (keep alive)");
                        return null;
                    }
                });
                log("hooked ActivityThread." + n);
            } catch (Throwable t) {
                log("hook " + n + " failed: " + t);
            }
        }
    }

    /** 记录进程拉起时间（用于确认保活 / 被拉起的频率） */
    private void hookAppCreate(ClassLoader cl) {
        Class<?> app = findClass(cl, "android.app.Application");
        if (app == null) return;
        try {
            final Method m = app.getDeclaredMethod("onCreate");
            hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                @Override
                public Object intercept(Chain chain) throws Throwable {
                    Object r = chain.proceed();
                    try {
                        String ts = new java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.CHINA)
                                .format(new java.util.Date());
                        log("[" + ts + "] 进程已拉起 pid=" + android.os.Process.myPid());
                    } catch (Throwable ignored) {
                    }
                    return r;
                }
            });
        } catch (Throwable t) {
            log("hook Application.onCreate failed: " + t);
        }
    }

    /* ================= 二、system_server 侧保活 ================= */

    private void hookSystemServer(ClassLoader cl) {
        if (!mInstalled.compareAndSet(false, true)) return;
        log("install system_server hooks (api=" + safeApi() + " fw=" + safeFw() + ")");
        hookProcessKill(cl);
        hookAmsKillBackground(cl);
        hookAmsForceStop(cl);
    }

    private void hookProcessKill(ClassLoader cl) {
        Class<?> proc = findClass(cl, "android.os.Process");
        if (proc == null) return;
        for (final Method m : proc.getDeclaredMethods()) {
            String n = m.getName();
            Class<?>[] ps = m.getParameterTypes();
            boolean match = ("killProcess".equals(n) || "killProcessQuiet".equals(n)) && ps.length == 1 && ps[0] == int.class;
            boolean group = "killProcessGroup".equals(n) && ps.length == 2 && ps[0] == int.class && ps[1] == int.class;
            if (!match && !group) continue;
            try {
                hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                    @Override
                    public Object intercept(Chain chain) throws Throwable {
                        try {
                            List<Object> args = chain.getArgs();
                            int pid = -1;
                            if (args.size() == 1 && args.get(0) instanceof Integer) pid = (Integer) args.get(0);
                            else if (args.size() == 2 && args.get(1) instanceof Integer) pid = (Integer) args.get(1);
                            if (!mInKillHook && pid > 0 && isTargetPid(pid)) {
                                mInKillHook = true;
                                try {
                                    log("blocked " + chain.getExecutable().getName() + " for pid=" + pid);
                                } finally {
                                    mInKillHook = false;
                                }
                                return null;
                            }
                        } catch (Throwable ignored) {
                        }
                        return chain.proceed();
                    }
                });
                log("hooked Process." + n);
            } catch (Throwable t) {
                log("hook Process." + n + " failed: " + t);
            }
        }
    }

    private void hookAmsKillBackground(ClassLoader cl) {
        Class<?> ams = findClass(cl, "com.android.server.am.ActivityManagerService");
        if (ams == null) return;
        for (final Method m : ams.getDeclaredMethods()) {
            if (!"killBackgroundProcesses".equals(m.getName())) continue;
            Class<?>[] ps = m.getParameterTypes();
            if (ps.length != 1 || ps[0] != String.class) continue;
            try {
                hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                    @Override
                    public Object intercept(Chain chain) throws Throwable {
                        try {
                            Object a = chain.getArgs().isEmpty() ? null : chain.getArgs().get(0);
                            if (a instanceof String && TARGET.equals(a)) {
                                log("blocked killBackgroundProcesses(" + a + ")");
                                return null;
                            }
                        } catch (Throwable ignored) {
                        }
                        return chain.proceed();
                    }
                });
                log("hooked ActivityManagerService.killBackgroundProcesses");
            } catch (Throwable t) {
                log("hook killBackgroundProcesses failed: " + t);
            }
        }
    }

    private void hookAmsForceStop(ClassLoader cl) {
        Class<?> ams = findClass(cl, "com.android.server.am.ActivityManagerService");
        if (ams == null) return;
        for (final Method m : ams.getDeclaredMethods()) {
            if (!"forceStopPackage".equals(m.getName()) && !"forceStopPackageEvenWhenStopping".equals(m.getName())) continue;
            Class<?>[] ps = m.getParameterTypes();
            if (ps.length < 1 || ps[0] != String.class) continue;
            try {
                hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                    @Override
                    public Object intercept(Chain chain) throws Throwable {
                        try {
                            Object a = chain.getArgs().isEmpty() ? null : chain.getArgs().get(0);
                            if (a instanceof String && TARGET.equals(a)) {
                                log("forceStopPackage(" + a + ") called, allowed; root watchdog will restart");
                            }
                        } catch (Throwable ignored) {
                        }
                        return chain.proceed();
                    }
                });
                log("hooked ActivityManagerService." + m.getName());
            } catch (Throwable t) {
                log("hook " + m.getName() + " failed: " + t);
            }
        }
    }

    /* ================= 三、SystemUI：开机自动输入 SIM PIN ================= */

    private void hookSystemUi(ClassLoader cl) {
        if (!mInstalled.compareAndSet(false, true)) return;
        log("install SystemUI SIM PIN hooks (api=" + safeApi() + " fw=" + safeFw() + ")");
        // ColorOS 主路径
        hookOplusCheck(cl, "com.oplusos.systemui.keyguard.security.view.KeyguardSimPinView");
        hookOplusCheck(cl, "com.oplusos.systemui.keyguard.security.view.BaseKeyguardSimView");
        hookOplusResume(cl);
        // AOSP 兜底路径
        hookAospController(cl);
        hookAospView(cl);
    }

    private void hookOplusCheck(ClassLoader cl, String className) {
        Class<?> c = findClass(cl, className);
        if (c == null) return;
        if (Modifier.isAbstract(c.getModifiers())) return;
        for (final Method m : c.getDeclaredMethods()) {
            if (!"checkSimPikOrPuk".equals(m.getName()) || m.getParameterTypes().length != 0) continue;
            try {
                hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                    @Override
                    public Object intercept(Chain chain) throws Throwable {
                        try {
                            injectOplusEntry(chain.getThisObject());
                        } catch (Throwable t) {
                            log("inject error: " + t);
                        }
                        return chain.proceed();
                    }
                });
                log("hooked " + className + ".checkSimPikOrPuk");
            } catch (Throwable t) {
                log("hook " + className + " failed: " + t);
            }
        }
    }

    private void hookOplusResume(ClassLoader cl) {
        Class<?> base = findClass(cl, "com.oplusos.systemui.keyguard.security.view.BaseKeyguardSimView");
        if (base == null) return;
        for (final Method m : base.getDeclaredMethods()) {
            if (!"onResume".equals(m.getName()) || m.getParameterTypes().length != 1
                    || m.getParameterTypes()[0] != int.class) continue;
            try {
                hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                    @Override
                    public Object intercept(Chain chain) throws Throwable {
                        Object result = chain.proceed();
                        try {
                            Object self = chain.getThisObject();
                            if (self != null && "com.oplusos.systemui.keyguard.security.view.KeyguardSimPinView"
                                    .equals(self.getClass().getName())) {
                                scheduleAutoSubmit(self, 0);
                            }
                        } catch (Throwable t) {
                            log("onResume post error: " + t);
                        }
                        return result;
                    }
                });
                log("hooked BaseKeyguardSimView.onResume");
            } catch (Throwable t) {
                log("hook BaseKeyguardSimView.onResume failed: " + t);
            }
        }
    }

    private void scheduleAutoSubmit(final Object view, final int attempt) {
        long delay = attempt == 0 ? 1200L : 1000L;
        try {
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        tryAutoSubmit(view, attempt);
                    } catch (Throwable t) {
                        log("auto-submit error: " + t);
                    }
                }
            }, delay);
        } catch (Throwable t) {
            log("scheduleAutoSubmit failed: " + t);
        }
    }

    private void tryAutoSubmit(Object view, int attempt) {
        if (view == null || mTriedInProcess.get()) return;
        Context ctx = ctxOf(view);
        initDeFiles(ctx);
        if (!isViewShown(view)) {
            if (attempt < 4) scheduleAutoSubmit(view, attempt + 1);
            return;
        }
        String pin = loadSimPin(ctx);
        if (pin == null || pin.length() < 4) {
            log("auto-submit: no SIM PIN");
            return;
        }
        String cur = callString(view, "getMEntry");
        if (cur != null && cur.length() >= 4) {
            log("auto-submit: entry already filled (user typing), skip");
            return;
        }
        Integer simState = simState(ctx, resolveSlot(view));
        if (simState != null && simState != TelephonyManager.SIM_STATE_PIN_REQUIRED) {
            log("auto-submit: sim state=" + simState + " not PIN_REQUIRED, skip");
            return;
        }
        if (!markTriedOnce(ctx)) return;
        log("auto-submit: injecting SIM PIN and submitting");
        try {
            callVoid(view, "setMEntry", pin);
            Method m = findMethod(view.getClass(), "checkSimPikOrPuk");
            if (m == null) return;
            m.setAccessible(true);
            m.invoke(view);
            log("auto-submit: checkSimPikOrPuk invoked");
        } catch (Throwable t) {
            log("auto-submit failed: " + t);
        }
    }

    private void injectOplusEntry(Object view) {
        if (view == null) return;
        Context ctx = ctxOf(view);
        initDeFiles(ctx);
        String pin = loadSimPin(ctx);
        if (pin == null || pin.length() < 4) return;
        String cur = callString(view, "getMEntry");
        if (cur != null && cur.length() >= 4) {
            log("entry already filled, skip");
            return;
        }
        if (!markTriedOnce(ctx)) return;
        try {
            callVoid(view, "setMEntry", pin);
            log("SIM PIN injected into mEntry");
        } catch (Throwable t) {
            log("setMEntry failed: " + t);
        }
    }

    /** 每次开机只尝试一次，防止 SIM 卡被锁（进程内 AtomicBoolean + DE 目录下按 boot_id 的标记文件） */
    private boolean markTriedOnce(Context ctx) {
        if (!mTriedInProcess.compareAndSet(false, true)) {
            log("SIM PIN already tried in this process, skip");
            return false;
        }
        String bootId = bootId();
        File dir = mDeFiles;
        if (dir != null) {
            try {
                File flag = new File(dir, SIM_FLAG_PREFIX + bootId);
                if (flag.exists()) {
                    log("SIM PIN already tried this boot, skip");
                    return false;
                }
                FileOutputStream fos = new FileOutputStream(flag);
                fos.write("1".getBytes(StandardCharsets.UTF_8));
                fos.close();
                return true;
            } catch (Throwable t) {
                log("write SIM flag failed: " + t);
            }
        }
        return true;
    }

    private int resolveSlot(Object view) {
        try {
            Object v = callInt(view, "getMSlotId");
            if (v instanceof Integer && (Integer) v >= 0) return (Integer) v;
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static Integer simState(Context ctx, int slot) {
        if (ctx == null) return null;
        try {
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            return tm == null ? null : tm.getSimState(slot);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isViewShown(Object view) {
        if (!(view instanceof View)) return true;
        try {
            View v = (View) view;
            return v.isAttachedToWindow() && v.getVisibility() == View.VISIBLE
                    && v.getWindowVisibility() == View.VISIBLE;
        } catch (Throwable t) {
            return true;
        }
    }

    /* ---------------- SIM PIN 读取：Provider → 本地缓存（都没有则返回空，不自动输入） ---------------- */

    /** 主程序 Provider 明确返回 auto=0 时清除本地缓存并返回空，确保开关关闭后本地开机 / 重启 / 远程重启都不再输入 PIN */
    private String loadSimPin(Context ctx) {
        SimConfig cfg = queryProviderSim(ctx);
        if (cfg != null && !cfg.auto) {
            clearCachedPin();
            log("auto-submit: disabled by user switch");
            return SIM_DEFAULT;
        }
        String p = cfg == null ? null : cfg.pin;
        if (p != null && p.length() >= 4) {
            cacheSimPin(p);
            return p;
        }
        String c = readCachedPin();
        if (c != null && c.length() >= 4) return c;
        return SIM_DEFAULT;
    }

    private static class SimConfig {
        boolean auto = true;
        String pin = null;
    }

    private SimConfig queryProviderSim(Context ctx) {
        if (ctx == null) return null;
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(Uri.parse(SIM_URI), null, null, null, null);
            if (c != null && c.moveToFirst()) {
                SimConfig cfg = new SimConfig();
                int ai = c.getColumnIndex("auto");
                if (ai >= 0) cfg.auto = !"0".equals(c.getString(ai));
                int pi = c.getColumnIndex("pin");
                if (pi >= 0) {
                    String v = c.getString(pi);
                    if (v != null && v.trim().length() >= 4) cfg.pin = v.trim();
                }
                return cfg;
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) {
                try { c.close(); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    private void clearCachedPin() {
        File dir = mDeFiles;
        if (dir == null) return;
        try { new File(dir, SIM_CACHE).delete(); } catch (Throwable ignored) {}
    }

    private void cacheSimPin(String pin) {
        File dir = mDeFiles;
        if (dir == null || pin == null) return;
        try {
            FileOutputStream fos = new FileOutputStream(new File(dir, SIM_CACHE));
            fos.write(mask(pin).getBytes(StandardCharsets.UTF_8));
            fos.close();
        } catch (Throwable ignored) {
        }
    }

    private String readCachedPin() {
        File dir = mDeFiles;
        if (dir == null) return null;
        File f = new File(dir, SIM_CACHE);
        if (!f.exists()) return null;
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(f);
            byte[] b = new byte[128];
            int n = fis.read(b);
            if (n <= 0) return null;
            return unmask(new String(b, 0, n, StandardCharsets.UTF_8).trim());
        } catch (Throwable t) {
            return null;
        } finally {
            if (fis != null) {
                try { fis.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static String mask(String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < b.length; i++) b[i] = (byte) (b[i] ^ SIM_KEY[i % SIM_KEY.length]);
        return Base64.encodeToString(b, Base64.NO_WRAP);
    }

    private static String unmask(String s) {
        byte[] b = Base64.decode(s, Base64.NO_WRAP);
        for (int i = 0; i < b.length; i++) b[i] = (byte) (b[i] ^ SIM_KEY[i % SIM_KEY.length]);
        return new String(b, StandardCharsets.UTF_8);
    }

    /* ---------------- AOSP 兜底 ---------------- */

    private void hookAospController(ClassLoader cl) {
        final Class<?> ctrl = findClass(cl, "com.android.keyguard.KeyguardSimPinViewController");
        if (ctrl == null) return;
        for (final Constructor<?> c : ctrl.getDeclaredConstructors()) {
            try {
                hook(c).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                    @Override
                    public Object intercept(Chain chain) throws Throwable {
                        final Object controller = chain.getThisObject();
                        Object result = chain.proceed();
                        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    tryFillAosp(controller);
                                } catch (Throwable t) {
                                    log("AOSP fill error: " + t);
                                }
                            }
                        }, 1800);
                        return result;
                    }
                });
            } catch (Throwable t) {
                log("hook AOSP controller failed: " + t);
            }
        }
    }

    private void hookAospView(ClassLoader cl) {
        Class<?> view = findClass(cl, "com.android.keyguard.KeyguardSimPinView");
        if (view == null) return;
        for (final Method m : view.getDeclaredMethods()) {
            if (!"checkPin".equals(m.getName()) || m.getParameterTypes().length != 1
                    || m.getParameterTypes()[0] != String.class) continue;
            try {
                hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(new Hooker() {
                    @Override
                    public Object intercept(Chain chain) throws Throwable {
                        List<Object> args = chain.getArgs();
                        Object a0 = args.isEmpty() ? null : args.get(0);
                        if (a0 == null || String.valueOf(a0).length() < 4) {
                            Object self = chain.getThisObject();
                            Context ctx = ctxOf(self);
                            initDeFiles(ctx);
                            String pin = loadSimPin(ctx);
                            if (pin != null) return chain.proceed(new Object[]{pin});
                        }
                        return chain.proceed();
                    }
                });
            } catch (Throwable t) {
                log("hook AOSP checkPin failed: " + t);
            }
        }
    }

    private void tryFillAosp(Object controller) {
        Context ctx = ctxOf(controller);
        initDeFiles(ctx);
        String pin = loadSimPin(ctx);
        if (pin == null || pin.length() < 4) return;
        if (!markTriedOnce(ctx)) return;
        View root = controller instanceof View ? (View) controller : null;
        if (root == null) {
            Object v = getFieldDeep(controller, "mView");
            if (v instanceof View) root = (View) v;
        }
        EditText et = root == null ? null : findEditText(root);
        if (et == null) return;
        et.setText(pin);
        et.setSelection(pin.length());
        for (String name : new String[]{"checkPin", "onPinEntered", "verifyPin"}) {
            Method m = findMethod(controller.getClass(), name);
            if (m == null) continue;
            try {
                m.setAccessible(true);
                if (m.getParameterTypes().length == 0) m.invoke(controller);
                else if (m.getParameterTypes()[0] == String.class) m.invoke(controller, pin);
                else continue;
                log("AOSP SIM PIN submitted via " + name);
                return;
            } catch (Throwable ignored) {
            }
        }
    }

    /* ---------------- 工具 ---------------- */

    private static boolean isTargetPid(int pid) {
        if (pid <= 0) return false;
        FileInputStream in = null;
        try {
            in = new FileInputStream("/proc/" + pid + "/cmdline");
            byte[] buf = new byte[128];
            int n = in.read(buf);
            if (n <= 0) return false;
            String s = new String(buf, 0, n, StandardCharsets.UTF_8);
            int z = s.indexOf('\0');
            if (z >= 0) s = s.substring(0, z);
            s = s.trim();
            return TARGET.equals(s) || s.startsWith(TARGET + ":");
        } catch (Throwable t) {
            return false;
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private Context ctxOf(Object obj) {
        try {
            if (obj instanceof View) {
                Context c = ((View) obj).getContext();
                if (c != null) return c;
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) return (Context) app;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void initDeFiles(Context ctx) {
        if (mDeFiles != null || ctx == null) return;
        try {
            Context de = ctx.createDeviceProtectedStorageContext();
            File d = de.getFilesDir();
            if (d != null) {
                d.mkdirs();
                mDeFiles = d;
            }
        } catch (Throwable ignored) {
        }
    }

    private static String bootId() {
        FileInputStream fis = null;
        try {
            fis = new FileInputStream("/proc/sys/kernel/random/boot_id");
            byte[] b = new byte[64];
            int n = fis.read(b);
            return n > 0 ? new String(b, 0, n, StandardCharsets.UTF_8).trim() : "unknown";
        } catch (Throwable t) {
            return "unknown";
        } finally {
            if (fis != null) {
                try { fis.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static EditText findEditText(View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                EditText e = findEditText(g.getChildAt(i));
                if (e != null) return e;
            }
        }
        return null;
    }

    private static Object getFieldDeep(Object obj, String name) {
        Class<?> c = obj == null ? null : obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (Throwable t) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static Object callInt(Object obj, String name) {
        try {
            Method m = findMethod(obj.getClass(), name);
            if (m == null) return null;
            m.setAccessible(true);
            return m.getParameterTypes().length == 0 ? m.invoke(obj) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String callString(Object obj, String name) {
        Object r = callInt(obj, name);
        return r instanceof String ? (String) r : null;
    }

    private static void callVoid(Object obj, String name, String arg) throws Throwable {
        Method m = findMethod(obj.getClass(), name, String.class);
        if (m == null) throw new NoSuchMethodError(name + "(String)");
        m.setAccessible(true);
        m.invoke(obj, arg);
    }

    private static Method findMethod(Class<?> c, String name) {
        Class<?> k = c;
        while (k != null) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterTypes().length == 0) return m;
            }
            k = k.getSuperclass();
        }
        return null;
    }

    private static Method findMethod(Class<?> c, String name, Class<?> arg) {
        Class<?> k = c;
        while (k != null) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterTypes().length == 1
                        && m.getParameterTypes()[0] == arg) return m;
            }
            k = k.getSuperclass();
        }
        return null;
    }

    private static Class<?> findClass(ClassLoader cl, String name) {
        try {
            return cl.loadClass(name);
        } catch (Throwable t) {
            return null;
        }
    }

    private String safeApi() {
        try {
            return String.valueOf(getApiVersion());
        } catch (Throwable t) {
            return "?";
        }
    }

    private String safeFw() {
        try {
            return getFrameworkName() + "/" + getFrameworkVersion();
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private void log(String s) {
        try {
            log(Log.INFO, TAG, s);
        } catch (Throwable ignored) {
        }
    }
}
