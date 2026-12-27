package com.qunyu.feishu.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.qunyu.feishu.guard.Guard;

/** 开机 / 应用更新后自动拉起前台服务（DE 存储，解锁前也可用）。 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            Intent s = new Intent(context, QyService.class);
            s.setAction(Guard.ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(s);
            else context.startService(s);
        } catch (Throwable ignored) {}
    }
}
