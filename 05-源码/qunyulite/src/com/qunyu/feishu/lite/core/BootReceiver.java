package com.qunyu.feishu.lite.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机只重新绑定通知监听，不启动任何常驻服务，也不申请 Root。 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        try { NotifyListener.requestRebindNow(ctx); } catch (Throwable ignored) {}
        // 旧版曾在这里自动调用 su 修白名单，会在开机时弹 Root 授权提示；现在 Root 只由用户手动点击触发。
    }
}
