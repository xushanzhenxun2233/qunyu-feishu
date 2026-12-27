package com.qunyu.feishu.core;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import com.qunyu.feishu.guard.Guard;
import com.qunyu.feishu.guard.Root;

import java.util.ArrayList;
import java.util.List;

/** 权限与系统状态检查工具。 */
public final class Perms {
    private Perms() {}

    public static boolean granted(Context c, String perm) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean sms(Context c) {
        return granted(c, Manifest.permission.RECEIVE_SMS) && granted(c, Manifest.permission.READ_SMS);
    }

    public static boolean phone(Context c) {
        return granted(c, Manifest.permission.READ_PHONE_STATE);
    }

    public static boolean callLog(Context c) {
        return granted(c, Manifest.permission.READ_CALL_LOG);
    }

    public static boolean contacts(Context c) {
        return granted(c, Manifest.permission.READ_CONTACTS);
    }

    public static boolean sendSms(Context c) {
        return granted(c, Manifest.permission.SEND_SMS);
    }

    public static boolean camera(Context c) {
        return granted(c, Manifest.permission.CAMERA);
    }

    public static boolean notifications(Context c) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return granted(c, "android.permission.POST_NOTIFICATIONS");
    }

    /** 通知使用权（NotificationListenerService 是否已授权） */
    public static boolean listener(Context c) {
        try {
            String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            if (flat == null) return false;
            return flat.contains(Guard.LISTENER_COMP) || flat.contains(Guard.PKG + "/" + Guard.LISTENER);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean overlay(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        try {
            return Settings.canDrawOverlays(c);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean ignoringBattery(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(Guard.PKG);
        } catch (Throwable t) {
            return false;
        }
    }

    private static volatile boolean rootChecked = false;
    private static volatile boolean rootOk = false;

    public static boolean rootCached() {
        return rootChecked && rootOk;
    }

    /** 在后台线程调用：检测 root 并缓存 */
    public static boolean checkRoot() {
        boolean ok = Root.available();
        rootOk = ok;
        rootChecked = true;
        return ok;
    }

    /** 运行时权限（会弹系统授权框的那部分） */
    public static String[] runtimePermissions() {
        List<String> l = new ArrayList<String>();
        l.add(Manifest.permission.RECEIVE_SMS);
        l.add(Manifest.permission.READ_SMS);
        l.add(Manifest.permission.SEND_SMS);
        l.add(Manifest.permission.READ_PHONE_STATE);
        l.add(Manifest.permission.READ_CALL_LOG);
        l.add(Manifest.permission.READ_CONTACTS);
        l.add(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= 33) l.add("android.permission.POST_NOTIFICATIONS");
        return l.toArray(new String[0]);
    }

    /** 未授予的运行时权限 */
    public static String[] missingRuntime(Context c) {
        List<String> l = new ArrayList<String>();
        for (String p : runtimePermissions()) {
            if (!granted(c, p)) l.add(p);
        }
        return l.toArray(new String[0]);
    }

    public static void requestRuntime(Activity a, int reqCode) {
        String[] miss = missingRuntime(a);
        if (miss.length == 0) return;
        a.requestPermissions(miss, reqCode);
    }

    public static void openListenerSettings(Context c) {
        try {
            c.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try {
                c.startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignored) {}
        }
    }

    public static void openOverlaySettings(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + Guard.PKG)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) {}
    }

    public static void openAppSettings(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + Guard.PKG)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) {}
    }

    public static void requestIgnoreBattery(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + Guard.PKG)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try {
                c.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignored) {}
        }
    }

    /** 在多任务管理界面隐藏本应用（ColorOS / 各厂商最近任务列表），减少被一键清理 / 杀后台的概率 */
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

    /** 首页 / 设置页用的待办提示：返回缺失的关键项名称列表 */
    public static List<String> missingKeyItems(Context c) {
        List<String> l = new ArrayList<String>();
        if (!sms(c)) l.add("短信权限");
        if (!phone(c) || !callLog(c)) l.add("电话与通话记录权限");
        if (!notifications(c)) l.add("通知权限");
        if (!listener(c)) l.add("通知使用权");
        if (!ignoringBattery(c)) l.add("电池优化白名单");
        if (!overlay(c)) l.add("悬浮窗权限");
        return l;
    }
}
