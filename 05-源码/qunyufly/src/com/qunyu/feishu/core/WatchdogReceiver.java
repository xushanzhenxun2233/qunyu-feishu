package com.qunyu.feishu.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.qunyu.feishu.guard.Guard;

/** 看门狗闹钟：进程被杀后由 AlarmManager 唤醒并重新拉起前台服务。 */
public class WatchdogReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            Intent s = new Intent(context, QyService.class);
            s.setAction(Guard.ACTION_CHECK);
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(s);
            else context.startService(s);
        } catch (Throwable ignored) {}
    }
}
