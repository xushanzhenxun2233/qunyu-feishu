package com.qunyu.feishu.lite.core;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/** 主力机轻量版权限工具：只保留转发必需的项，不检测 Root / 悬浮窗 / 保活白名单。 */
public final class Perms {
    public static final String PKG = "com.qunyu.feishu.lite";

    private Perms() {}

    public static boolean granted(Context c, String perm) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean sms(Context c) {
        return granted(c, Manifest.permission.RECEIVE_SMS);
    }

    public static boolean phone(Context c) { return granted(c, Manifest.permission.READ_PHONE_STATE); }
    public static boolean callLog(Context c) { return granted(c, Manifest.permission.READ_CALL_LOG); }
    public static boolean contacts(Context c) { return granted(c, Manifest.permission.READ_CONTACTS); }
    public static boolean sendSms(Context c) { return granted(c, Manifest.permission.SEND_SMS); }
    public static boolean camera(Context c) { return true; }

    public static boolean notifications(Context c) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return granted(c, "android.permission.POST_NOTIFICATIONS");
    }

    public static boolean listener(Context c) {
        try {
            String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            return flat != null && flat.contains(PKG + "/");
        } catch (Throwable t) {
            return false;
        }
    }

    /** 悬浮窗：验证码一键填充的顶部气泡需要（未授予时仍有通知 + 剪贴板） */
    public static boolean overlay(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        try { return Settings.canDrawOverlays(c); } catch (Throwable t) { return false; }
    }
    public static boolean ignoringBattery(Context c) {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
        } catch (Throwable t) { return false; }
    }
    public static boolean rootCached() { return RootKeep.cachedRoot(); }
    public static boolean checkRoot() { return RootKeep.check(); }

    public static String[] runtimePermissions() {
        List<String> l = new ArrayList<String>();
        l.add(Manifest.permission.RECEIVE_SMS);
        l.add(Manifest.permission.SEND_SMS);
        l.add(Manifest.permission.READ_PHONE_STATE);
        l.add(Manifest.permission.READ_CALL_LOG);
        l.add(Manifest.permission.READ_CONTACTS);
        if (Build.VERSION.SDK_INT >= 33) l.add("android.permission.POST_NOTIFICATIONS");
        return l.toArray(new String[0]);
    }

    public static String[] missingRuntime(Context c) {
        List<String> l = new ArrayList<String>();
        for (String p : runtimePermissions()) if (!granted(c, p)) l.add(p);
        return l.toArray(new String[0]);
    }

    public static void requestRuntime(Activity a, int reqCode) {
        String[] miss = missingRuntime(a);
        if (miss.length != 0) a.requestPermissions(miss, reqCode);
    }

    public static void openListenerSettings(Context c) {
        try {
            c.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try { c.startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Throwable ignored) {}
        }
    }

    public static void openOverlaySettings(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + PKG)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            openAppSettings(c);
        }
    }
    public static void requestIgnoreBattery(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + PKG)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try {
                c.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignored) {}
        }
    }

    /** 在多任务管理界面隐藏本应用，减少被一键清理 / 杀后台的概率 */
    public static void hideFromRecents(Activity a) {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return;
            java.util.List<android.app.ActivityManager.AppTask> tasks = am.getAppTasks();
            if (tasks == null) return;
            for (android.app.ActivityManager.AppTask t : tasks) {
                try { t.setExcludeFromRecents(true); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    public static void openAppSettings(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + PKG)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) {}
    }

    public static List<String> missingKeyItems(Context c) {
        List<String> l = new ArrayList<String>();
        if (!sms(c)) l.add("短信权限");
        if (!phone(c) || !callLog(c)) l.add("电话与通话记录权限");
        if (!sendSms(c)) l.add("发送短信权限（互传用）");
        if (!notifications(c)) l.add("通知权限");
        if (!listener(c)) l.add("通知使用权");
        if (!overlay(c)) l.add("悬浮窗权限（验证码气泡）");
        if (!rootCached()) l.add("Root 权限（后台保活）");
        return l;
    }
}
